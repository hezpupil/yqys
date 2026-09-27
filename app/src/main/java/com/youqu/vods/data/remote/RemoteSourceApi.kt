package com.youqu.vods.data.remote

import com.youqu.vods.data.model.VodSource
import com.youqu.vods.util.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 远程数据源配置（sources.json）客户端。
 *
 * 支持两种形态：
 *   [ {name, api}, ... ]
 *   { "sources": [ {name, api, enabled, id}, ... ] }   （也兼容 list / data）
 *
 * 字段别名：name/title、api/url/接口/address、enabled/enable、id/key。
 */
class RemoteSourceApi(client: OkHttpClient) {

    private val http = client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun fetch(url: String): List<VodSource> = withContext(Dispatchers.IO) {
        val u = url.trim()
        if (u.isBlank()) throw IOException("尚未配置远程数据源地址")
        val req = Request.Builder()
            .url(u)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("User-Agent", UA)
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) throw IOException("空响应")
            parse(json.parseToJsonElement(body))
        }
    }

    fun parse(root: JsonElement): List<VodSource> {
        val arr: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> (root["sources"] as? JsonArray)
                ?: (root["list"] as? JsonArray)
                ?: (root["data"] as? JsonArray)
                ?: (root["items"] as? JsonArray)
                ?: JsonArray(emptyList())
            else -> JsonArray(emptyList())
        }
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val api = firstNonBlank(o, "api", "url", "接口", "address", "link")
            val name = firstNonBlank(o, "name", "title", "名称", "remark")
            if (api.isBlank()) return@mapNotNull null
            val key = firstNonBlank(o, "id", "key", "code").ifBlank { api }
            val enabledRaw = firstNonBlank(o, "enabled", "enable", "status")
            VodSource(
                id = "remote_" + key.hashCode().toString().replace("-", "n"),
                name = name.ifBlank { api.substringBefore("?").removePrefix("http://").removePrefix("https://") },
                api = api,
                enabled = enabledRaw.isBlank() ||
                    enabledRaw.equals("true", true) ||
                    enabledRaw == "1" ||
                    enabledRaw.equals("on", true),
                remote = true,
                remoteKey = key,
            )
        }
    }

    private fun firstNonBlank(o: JsonObject, vararg keys: String): String {
        for (k in keys) {
            val v = Fmt.anyStr(o[k]).trim()
            if (v.isNotBlank()) return v
        }
        return ""
    }

    companion object {
        const val UA = "YouQuVods/1.1 (Android; sources)"
    }
}
