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
import java.io.IOException
import java.util.Calendar

/** 首页一个分区：电影 / 电视剧 / 综艺 / 动漫 各取最新 8 条 */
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
            var lastError: String? = null
            for (s in candidates) {
                try {
                    val cats = repo.categories(s)
                    val list = loadSections(s, cats)
                    if (list.isEmpty()) throw IOException("该站点暂无内容")
                    categories = cats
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

    /** 并发拉取四个分区；某个分区没匹配到分类就跳过 */
    private suspend fun loadSections(
        source: VodSource,
        cats: List<Category>,
    ): List<HomeSection> = coroutineScope {
        SECTION_DEFS.map { (title, keys) ->
            async {
                val ids = matchTypeIds(cats, keys)
                HomeSection(
                    title = title,
                    typeId = ids.firstOrNull(),
                    items = fetchLatest(source, ids),
                )
            }
        }.awaitAll().filter { it.items.isNotEmpty() }
    }

    /** 一个分区可能对应父分类 + 若干子分类，各取一批后按时间倒序合并取前 8 */
    private suspend fun fetchLatest(source: VodSource, ids: List<String>): List<VodItem> = coroutineScope {
        if (ids.isEmpty()) return@coroutineScope emptyList()
        ids.map { id ->
            async {
                runCatching {
                    repo.videos(source, id, 1, VodFilter(), HOME_SECTION_SIZE).items
                }.getOrDefault(emptyList())
            }
        }.awaitAll()
            .flatten()
            .distinctBy { it.vodId }
            .sortedByDescending { it.time }
            .take(HOME_SECTION_SIZE)
    }

    /**
     * 分类匹配：先按「完全相同」的名字找（如 电影 / 电视剧 / 综艺 / 动漫），
     * 找不到再退化为包含匹配（如 连续剧、国产动漫）。
     * 命中后追加其下子分类 id（父分类本身常常不挂影片），最多取 3 个。
     */
    private fun matchTypeIds(cats: List<Category>, keys: List<String>): List<String> {
        if (cats.isEmpty()) return emptyList()
        val exact = cats.filter { c -> keys.any { c.typeName == it } }
        val matched = if (exact.isNotEmpty()) {
            exact
        } else {
            cats.filter { c -> keys.any { k -> c.typeName.contains(k) } }
        }
        if (matched.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        matched.forEach { out.add(it.typeId) }
        matched.forEach { m ->
            cats.filter { it.parentId == m.typeId }.forEach { out.add(it.typeId) }
        }
        return out.distinct().take(3)
    }

    companion object {
        const val HOME_SECTION_SIZE = 8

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
