package com.youqu.vods.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youqu.vods.data.local.SourceStore
import com.youqu.vods.data.model.Category
import com.youqu.vods.data.model.VodFilter
import com.youqu.vods.data.model.VodItem
import com.youqu.vods.data.model.VodSource
import com.youqu.vods.data.remote.VodApi
import com.youqu.vods.data.repo.SourceHealth
import com.youqu.vods.data.repo.VodRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.Calendar

/** 首页一个分区：电影 / 电视剧 / 综艺 / 动漫 各取最新 6 条（不足则补齐） */
data class HomeSection(
    val title: String,
    val typeId: String?,
    val items: List<VodItem>,
)

class HomeViewModel(
    private val repo: VodRepository,
    private val sourceStore: SourceStore,
    private val health: SourceHealth,
) : ViewModel() {

    var sources by mutableStateOf<List<VodSource>>(emptyList())
        private set
    var currentSource by mutableStateOf<VodSource?>(null)
        private set
    var categories by mutableStateOf<List<Category>>(emptyList())
        private set
    var sections by mutableStateOf<List<HomeSection>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var loadJob: Job? = null
    private var loadedFor: String? = null

    /**
     * 页面入口：保证首页展示的是「设置里选中的、且当前能正常请求」的站点内容。
     * - 设置里切换了数据源 → 重新加载
     * - 远程源同步完成 / 还没有加载过 → 重新加载
     */
    fun ensure(currentId: String?) {
        if (loadedFor == currentId && currentSource != null) return
        loadedFor = currentId
        refresh()
    }

    fun refresh() {
        val all = sourceStore.sources.value
        sources = all
        val enabled = all.filter { it.enabled }.ifEmpty { all }
        if (enabled.isEmpty()) {
            loadJob?.cancel()
            currentSource = null
            sections = emptyList()
            error = null
            loading = false
            return
        }
        val current = sourceStore.current()
        val candidates = health.ordered(enabled, current)

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            loading = true
            error = null
            sections = emptyList()
            var lastError: String? = null
            for (s in candidates) {
                try {
                    val list = withTimeout(SOURCE_TIMEOUT_MS) {
                        val cats = repo.categories(s)
                        val result = loadSections(s, cats)
                        categories = cats
                        result
                    }
                    if (list.isEmpty()) throw IOException("该站点暂无内容")
                    sections = list
                    currentSource = s
                    health.markGood(s.id)
                    loadedFor = s.id
                    if (current?.id != s.id) sourceStore.setCurrent(s.id)
                    error = null
                    loading = false
                    return@launch
                } catch (e: Exception) {
                    lastError = e.message ?: e.toString()
                    health.markBad(s.id)
                }
            }
            currentSource = null
            sections = emptyList()
            error = "数据源均无法访问（${lastError ?: "未知错误"}），可到设置里更换数据源"
            loading = false
        }
    }

    /** 并发拉取四个分区；每完成一个分区就立即显示，不等最慢的分区 */
    private suspend fun loadSections(
        source: VodSource,
        cats: List<Category>,
    ): List<HomeSection> = coroutineScope {
        val results = arrayOfNulls<HomeSection>(SECTION_DEFS.size)
        SECTION_DEFS.mapIndexed { idx, (title, keys) ->
            async {
                val sec = withTimeoutOrNull(SECTION_TIMEOUT_MS) {
                    val matched = matchCategories(cats, keys)
                    val ids = expandIds(cats, matched)
                    val accept = acceptNames(cats, matched, keys)
                    HomeSection(
                        title = title,
                        typeId = matched.firstOrNull()?.typeId,
                        items = fillUpTo(source, ids, accept),
                    )
                }
                results[idx] = sec
                // 渐进式发布：先出内容的分区先显示，避免整页被慢分区卡住
                sections = results.filterNotNull().filter { it.items.isNotEmpty() }
            }
        }.awaitAll()
        results.filterNotNull().filter { it.items.isNotEmpty() }
    }

    /**
     * 取满 HOME_SECTION_SIZE 条为止，逐级放宽：
     * 1) 命中分类（父 + 子）第 1 页
     * 2) 仍不够 → 再取第 2 页
     * 3) 仍不够 → 用站点「全部最新」补齐（只收类型名对得上的，避免串分类）
     */
    private suspend fun fillUpTo(
        source: VodSource,
        ids: List<String>,
        accept: Set<String>,
        want: Int = HOME_SECTION_SIZE,
    ): List<VodItem> {
        if (ids.isEmpty()) return emptyList()
        val acc = LinkedHashMap<String, VodItem>()

        fun merge(list: List<VodItem>, checkType: Boolean) {
            for (item in list) {
                if (acc.containsKey(item.vodId)) continue
                if (checkType && accept.isNotEmpty() && !nameMatches(item.typeName, accept)) continue
                acc[item.vodId] = item
            }
        }

        merge(withTimeoutOrNull(ROUND_TIMEOUT_MS) { fetchRound(source, ids, 1) }.orEmpty(), false)
        if (acc.size < want) {
            merge(withTimeoutOrNull(ROUND_TIMEOUT_MS) { fetchRound(source, ids, 2) }.orEmpty(), false)
        }
        if (acc.size < want) {
            val latest = withTimeoutOrNull(ROUND_TIMEOUT_MS) {
                runCatching {
                    repo.videos(source, null, 1, VodFilter(), FALLBACK_FETCH_SIZE).items
                }.getOrDefault(emptyList())
            }.orEmpty()
            merge(latest, true)
        }
        return acc.values.sortedByDescending { it.time }.take(want)
    }

    /** 并发拉取若干分类的同一页，任一分类失败不影响其它 */
    private suspend fun fetchRound(
        source: VodSource,
        ids: List<String>,
        page: Int,
    ): List<VodItem> = coroutineScope {
        ids.map { id ->
            async {
                runCatching {
                    repo.videos(source, id, page, VodFilter(), SECTION_FETCH_SIZE).items
                }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten()
    }

    /**
     * 分类匹配：先按「完全相同」的名字找（如 电影 / 电视剧 / 综艺 / 动漫），
     * 找不到再退化为包含匹配（如 连续剧、国产动漫）。
     */
    private fun matchCategories(cats: List<Category>, keys: List<String>): List<Category> {
        if (cats.isEmpty()) return emptyList()
        val exact = cats.filter { c -> keys.any { c.typeName == it } }
        return if (exact.isNotEmpty()) exact else cats.filter { c -> keys.any { k -> c.typeName.contains(k) } }
    }

    /** 命中分类 + 其子分类（父分类本身常常不挂影片），最多 MAX_BRANCH 个 */
    private fun expandIds(cats: List<Category>, matched: List<Category>): List<String> {
        if (matched.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        matched.forEach { out.add(it.typeId) }
        matched.forEach { m ->
            cats.filter { it.parentId == m.typeId }.forEach { out.add(it.typeId) }
        }
        return out.distinct().take(MAX_BRANCH)
    }

    /** 补齐阶段用于校验「这条是不是本分区的」：命中分类名 + 子分类名 + 关键词 */
    private fun acceptNames(
        cats: List<Category>,
        matched: List<Category>,
        keys: List<String>,
    ): Set<String> {
        val out = LinkedHashSet<String>()
        keys.forEach { out.add(it) }
        matched.forEach { m ->
            out.add(m.typeName)
            cats.filter { it.parentId == m.typeId }.forEach { out.add(it.typeName) }
        }
        return out
    }

    private fun nameMatches(typeName: String, accept: Set<String>): Boolean {
        val t = typeName.trim()
        if (t.isEmpty()) return false
        return accept.any { t == it || t.contains(it) }
    }

    companion object {
        /** 首页每个分区展示条数 */
        const val HOME_SECTION_SIZE = 6
        /** 每个分类单页请求条数（多取一些，便于合并去重后仍有 6 条） */
        const val SECTION_FETCH_SIZE = 12
        /** 兜底「站点最新」请求条数 */
        const val FALLBACK_FETCH_SIZE = 30
        /** 一个分区最多并发请求多少个分类（过多会导致慢源排队拖慢首屏） */
        const val MAX_BRANCH = 4
        private const val SOURCE_TIMEOUT_MS = 15_000L
        private const val SECTION_TIMEOUT_MS = 10_000L
        private const val ROUND_TIMEOUT_MS = 6_000L

        /** 首页四个分区及其关键词（站点命名不统一，做多关键词兜底） */
        val SECTION_DEFS: List<Pair<String, List<String>>> = listOf(
            "电影" to listOf("电影"),
            "电视剧" to listOf("电视剧", "连续剧", "剧集", "国产剧"),
            "综艺" to listOf("综艺"),
            "动漫" to listOf("动漫", "动画"),
        )

        fun years(): List<String> {
            val now = Calendar.getInstance().get(Calendar.YEAR)
            return (now downTo now - 10).map { it.toString() } + VodApi.YEAR_OLDER
        }

        val AREAS: List<String> = listOf(
            "中国大陆", "中国香港", "中国台湾", "美国", "韩国",
            "日本", "泰国", "英国", "德国", "法国", "印度", "西班牙",
        )
    }
}
