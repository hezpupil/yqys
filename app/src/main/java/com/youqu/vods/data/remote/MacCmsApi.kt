package com.youqu.vods.data.remote

import com.youqu.vods.data.model.Category
import com.youqu.vods.data.model.Episode
import com.youqu.vods.data.model.PageData
import com.youqu.vods.data.model.PlayGroup
import com.youqu.vods.data.model.VodDetail
import com.youqu.vods.data.model.VodItem
import com.youqu.vods.data.model.VodSource
import com.youqu.vods.util.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * MacCMS(苹果CMS) V10 标准 JSON 采集接口客户端。
 *
 * 接口形态：
 *   {base}/?ac=list&pg=1[&t=分类id]      简略列表（含 class 分类表，但**不含封面**）
 *   {base}/?ac=videolist&pg=1[&t=]      完整列表（含 vod_pic / vod_content 等全部字段）
 *   {base}/?ac=videolist&wd=关键词&pg=1  搜索
 *   {base}/?ac=detail&ids=123            详情（含 vod_play_url）
 *
 * 关键：ac=list 只返回 vod_id/name/type/time/remarks 等 8 个字段，没有 vod_pic，
 * 所以所有需要封面的列表都必须用 ac=videolist，ac=list 仅用于取分类表与兜底。
 */
class MacCmsApi(client: OkHttpClient) {

    private val http = client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /** 归一化用户填写的接口地址：兼容只填域名 / 填完整 provide/vod 地址两种情况 */
    fun normalizeApi(raw: String): String {
        var u = raw.trim()
        if (!u.startsWith("http")) u = "http://$u"
        u = u.substringBefore("?").trimEnd('/')
        if (!u.contains("/provide/")) u = "$u/api.php/provide/vod"
        return u
    }

    private suspend fun getJson(url: String): JsonObject = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .build()
        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            if (body.isBlank()) throw IOException("空响应")
            json.parseToJsonElement(body).jsonObject
        }
    }

    private fun parseItems(source: VodSource, obj: JsonObject): List<VodItem> {
        val arr = obj["list"] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = Fmt.anyStr(o["vod_id"])
            if (id.isBlank()) return@mapNotNull null
            VodItem(
                sourceId = source.id,
                vodId = id,
                name = Fmt.anyStr(o["vod_name"]),
                pic = Fmt.absPicUrl(pickPic(o), source.api),
                remarks = Fmt.anyStr(o["vod_remarks"]),
                typeName = Fmt.anyStr(o["type_name"]),
            )
        }
    }

    /** 封面字段在不同站点叫法不一，逐个回退取第一个非空值 */
    private fun pickPic(o: JsonObject): String {
        for (key in PIC_KEYS) {
            val v = Fmt.anyStr(o[key]).trim()
            if (v.isNotBlank() && v != "null") return v
        }
        return ""
    }

    private fun parseCategories(obj: JsonObject): List<Category> =
        (obj["class"] as? JsonArray)?.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val tid = Fmt.anyStr(o["type_id"])
            val tname = Fmt.anyStr(o["type_name"])
            if (tid.isBlank() || tname.isBlank()) null else Category(tid, tname)
        }.orEmpty()

    private fun parsePage(source: VodSource, obj: JsonObject): PageData = PageData(
        page = Fmt.anyInt(obj["page"]).coerceAtLeast(1),
        pageCount = Fmt.anyInt(obj["pagecount"]).coerceAtLeast(1),
        items = parseItems(source, obj),
    )

    /**
     * 首页：分类表 + 第一页完整数据。
     * - 数据（含封面）优先 ac=videolist
     * - 分类表优先从 videolist 取，取不到再单独请求 ac=list
     * - 两者都失败才抛错
     */
    suspend fun home(source: VodSource): Pair<List<Category>, PageData> {
        val base = normalizeApi(source.api)
        val full = runCatching { getJson("$base/?ac=videolist&pg=1") }.getOrNull()
        val brief = if (full == null || parseCategories(full).isEmpty()) {
            runCatching { getJson("$base/?ac=list&pg=1") }.getOrNull()
        } else {
            null
        }
        val cats = full?.let(::parseCategories)?.takeIf { it.isNotEmpty() }
            ?: brief?.let(::parseCategories).orEmpty()
        val page = full?.let { parsePage(source, it) }
            ?: brief?.let { parsePage(source, it) }
            ?: throw IOException("数据源暂时不可用，请到设置里更换数据源")
        return cats to page
    }

    /** 列表：优先 ac=videolist（带封面），失败兜底 ac=list */
    suspend fun list(source: VodSource, typeId: String?, page: Int): PageData {
        val t = if (typeId.isNullOrBlank() || typeId == "0") "" else "&t=$typeId"
        val p = page.coerceAtLeast(1)
        val base = normalizeApi(source.api)
        val full = runCatching { getJson("$base/?ac=videolist&pg=$p$t") }.getOrNull()
        if (full != null) return parsePage(source, full)
        return parsePage(source, getJson("$base/?ac=list&pg=$p$t"))
    }

    /** 搜索：优先 ac=videolist&wd=，失败兜底 ac=detail&wd= */
    suspend fun search(source: VodSource, wd: String, page: Int = 1): PageData {
        val kw = URLEncoder.encode(wd.trim(), "UTF-8")
        val p = page.coerceAtLeast(1)
        val base = normalizeApi(source.api)
        val full = runCatching { getJson("$base/?ac=videolist&wd=$kw&pg=$p") }.getOrNull()
        if (full != null) return parsePage(source, full)
        return parsePage(source, getJson("$base/?ac=detail&wd=$kw&pg=$p"))
    }

    suspend fun detail(source: VodSource, vodId: String): VodDetail {
        val obj = getJson("${normalizeApi(source.api)}/?ac=detail&ids=$vodId")
        val arr = obj["list"] as? JsonArray ?: throw IOException("未找到该影片")
        val o = arr.firstOrNull() as? JsonObject ?: throw IOException("未找到该影片")
        val groups = parsePlayGroups(Fmt.anyStr(o["vod_play_from"]), Fmt.anyStr(o["vod_play_url"]))
        if (groups.isEmpty()) throw IOException("没有可播放的 m3u8 地址（本应用仅支持 m3u8 源）")
        return VodDetail(
            sourceId = source.id,
            vodId = vodId,
            name = Fmt.anyStr(o["vod_name"]),
            pic = Fmt.absPicUrl(pickPic(o), source.api),
            typeName = Fmt.anyStr(o["type_name"]),
            year = Fmt.anyStr(o["vod_year"]),
            area = Fmt.anyStr(o["vod_area"]),
            remarks = Fmt.anyStr(o["vod_remarks"]),
            content = Fmt.stripHtml(Fmt.anyStr(o["vod_content"])),
            groups = groups,
        )
    }

    /**
     * 解析 vod_play_from / vod_play_url：
     *   from: "线路A$$$线路B"
     *   url : "第1集$http://..#第2集$http://..$$$第1集$http://.."
     * 仅保留 m3u8 播放地址，其余格式（mp4 等）播放不了，直接过滤。
     */
    fun parsePlayGroups(from: String, urls: String): List<PlayGroup> {
        val names = from.split("$$$").map { it.trim() }
        return urls.split("$$$").mapIndexedNotNull { i, groupRaw ->
            val eps = groupRaw.split("#").mapNotNull { epRaw ->
                val parts = epRaw.split("$")
                if (parts.size < 2) return@mapNotNull null
                val name = parts[0].trim()
                val url = parts.drop(1).joinToString("$").trim()
                if (name.isBlank() || url.isBlank()) null else Episode(name, url)
            }.filter { it.url.contains("m3u8", ignoreCase = true) }
            if (eps.isEmpty()) null else PlayGroup(
                from = names.getOrNull(i)?.takeIf { it.isNotBlank() } ?: "线路${i + 1}",
                episodes = eps,
            )
        }
    }

    companion object {
        const val UA =
            "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

        private val PIC_KEYS = listOf(
            "vod_pic", "vod_pic_thumb", "vod_pic_slide", "vod_pic_screenshot", "pic", "pic_url",
        )
    }
}
