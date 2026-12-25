package com.youqu.vods.ui.list

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youqu.vods.data.local.SourceStore
import com.youqu.vods.data.model.Category
import com.youqu.vods.data.model.PageData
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

/**
 * 列表页：顶部多级筛选（类型两级 / 年份 / 地区 / 时间排序）+ 分页浏览。
 *
 * 类型分两级：一级选中时，会把其下所有二级分类的数据一起拉回来合并展示
 * （不少站点的父分类本身不挂影片，影片全在二级分类里）。
 */
class ListViewModel(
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
    /** 一级分类 */
    var topCategories by mutableStateOf<List<Category>>(emptyList())
        private set
    /** 当前一级分类下的二级分类（为空则不显示二级行） */
    var subCategories by mutableStateOf<List<Category>>(emptyList())
        private set
    var selectedTopId by mutableStateOf<String?>(null)
        private set
    var selectedSubId by mutableStateOf<String?>(null)
        private set
    var items by mutableStateOf<List<VodItem>>(emptyList())
        private set
    var page by mutableIntStateOf(1)
        private set
    var pageCount by mutableIntStateOf(1)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** 年份 / 地区 / 时间排序 */
    var filter by mutableStateOf(VodFilter())
        private set

    private var loadJob: Job? = null
    private var loadedFor: String? = null
    private var pendingType: String? = null

    /** 页面入口：跟随设置里选中的数据源；该源不可用则自动顺延 */
    fun ensure(currentId: String?) {
        if (loadedFor == currentId && currentSource != null) return
        loadedFor = currentId
        refresh()
    }

    /** 首页「更多」跳转过来时，直接选中对应分类（可能是父分类 id） */
    fun applyPendingType(typeId: String?) {
        pendingType = typeId
        if (typeId != null && currentSource != null) {
            applyType(typeId)
            goPage(1)
        }
    }

    fun refresh() {
        val all = sourceStore.sources.value
        sources = all
        val enabled = all.filter { it.enabled }.ifEmpty { all }
        if (enabled.isEmpty()) {
            loadJob?.cancel()
            currentSource = null
            items = emptyList()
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
                    currentSource = s
                    categories = cats
                    topCategories = splitTop(cats)
                    health.markGood(s.id)
                    loadedFor = s.id
                    if (current?.id != s.id) sourceStore.setCurrent(s.id)
                    val wantType = pendingType
                    pendingType = null
                    if (wantType != null) {
                        applyType(wantType)
                        goPageInternal(1)
                    } else {
                        selectedTopId = null
                        selectedSubId = null
                        subCategories = emptyList()
                        val first = loadPage(s, 1)
                        page = first.page
                        pageCount = first.pageCount
                        items = first.items
                    }
                    loading = false
                    return@launch
                } catch (e: Exception) {
                    lastError = e.message ?: e.toString()
                    health.markBad(s.id)
                }
            }
            currentSource = null
            items = emptyList()
            error = "数据源均无法访问（${lastError ?: "未知错误"}），可到设置里更换数据源"
            loading = false
        }
    }

    /** 选一级分类：自动带出二级列表，并把二级内容一起合并进来 */
    fun selectTop(typeId: String?) {
        selectedTopId = typeId
        selectedSubId = null
        subCategories = if (typeId == null) emptyList() else childrenOf(typeId)
        goPage(1)
    }

    /** 选二级分类 */
    fun selectSub(typeId: String?) {
        selectedSubId = typeId
        goPage(1)
    }

    fun setYear(year: String?) {
        val v = if (year.isNullOrBlank() || year == ALL) "" else year
        if (v == filter.year) return
        filter = filter.copy(year = v)
        goPage(1)
    }

    fun setArea(area: String?) {
        val v = if (area.isNullOrBlank() || area == ALL) "" else area
        if (v == filter.area) return
        filter = filter.copy(area = v)
        goPage(1)
    }

    fun setNewestFirst(newestFirst: Boolean) {
        if (newestFirst == filter.newestFirst) return
        filter = filter.copy(newestFirst = newestFirst)
        goPage(1)
    }

    fun resetFilter() {
        filter = VodFilter()
        goPage(1)
    }

    fun goPage(target: Int) {
        if (currentSource == null) return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            goPageInternal(target)
        }
    }

    private suspend fun goPageInternal(target: Int) {
        val s = currentSource ?: return
        val p = target.coerceIn(1, pageCount.coerceAtLeast(1))
        loading = true
        error = null
        try {
            val data = withTimeout(PAGE_TIMEOUT_MS) { loadPage(s, p) }
            page = data.page
            pageCount = data.pageCount
            items = data.items
        } catch (e: Exception) {
            error = "加载失败：${e.message}"
        } finally {
            loading = false
        }
    }

    /** 按当前「一级 / 二级」选择加载一页；选中一级时合并其下所有二级分类 */
    private suspend fun loadPage(s: VodSource, p: Int): PageData = coroutineScope {
        val ids = effectiveIds()
        when {
            ids.isEmpty() -> repo.videos(s, null, p, filter)
            ids.size == 1 -> repo.videos(s, ids.first(), p, filter)
            else -> {
                val size = (48 / ids.size).coerceIn(6, VodApi.DEFAULT_PAGE_SIZE)
                val results = ids.map { id ->
                    async {
                        withTimeoutOrNull(BRANCH_TIMEOUT_MS) {
                            runCatching { repo.videos(s, id, p, filter, size) }.getOrNull()
                        }
                    }
                }.awaitAll().filterNotNull()
                val ok = results.filter { it.items.isNotEmpty() }
                if (ok.isEmpty()) throw IOException("该分类下没有内容")
                val merged = ok.flatMap { it.items }
                    .distinctBy { it.vodId }
                    .let {
                        if (filter.newestFirst) it.sortedByDescending { it.time }
                        else it.sortedBy { it.time }
                    }
                PageData(
                    page = ok.maxOf { it.page },
                    pageCount = ok.maxOf { it.pageCount },
                    items = merged,
                )
            }
        }
    }

    /** 实际要请求的分类 id：选中二级→只要它；选中一级→它 + 所有二级；都没选→全部 */
    private fun effectiveIds(): List<String> {
        val sub = selectedSubId
        if (!sub.isNullOrBlank()) return listOf(sub)
        val top = selectedTopId
        if (top.isNullOrBlank()) return emptyList()
        val children = childrenOf(top).map { it.typeId }
        return (listOf(top) + children).distinct().take(MAX_BRANCH)
    }

    private fun childrenOf(parentId: String): List<Category> =
        categories.filter { it.parentId == parentId }

    /** 首页传来的可能是父分类 id 也可能是子分类 id，这里还原成两级选择 */
    private fun applyType(typeId: String) {
        val c = categories.firstOrNull { it.typeId == typeId }
        if (c == null || c.isTop) {
            selectedTopId = typeId
            selectedSubId = null
            subCategories = childrenOf(typeId)
            return
        }
        val parent = c.parentId.takeIf { it.isNotBlank() && it != "0" }
        if (parent != null && categories.any { it.typeId == parent }) {
            selectedTopId = parent
            selectedSubId = c.typeId
            subCategories = childrenOf(parent)
        } else {
            selectedTopId = c.typeId
            selectedSubId = null
            subCategories = childrenOf(c.typeId)
        }
    }

    /** 站点没给层级（全部 type_pid=0）时，把所有分类当一级 */
    private fun splitTop(cats: List<Category>): List<Category> {
        val tops = cats.filter { it.isTop }
        return if (tops.isEmpty()) cats else tops
    }

    fun prevPage() = goPage(page - 1)
    fun nextPage() = goPage(page + 1)

    companion object {
        const val ALL = "全部"
        /** 一级分类最多并发合并多少个二级分类 */
        const val MAX_BRANCH = 6
        private const val PAGE_TIMEOUT_MS = 12_000L
        private const val BRANCH_TIMEOUT_MS = 6_000L
    }
}
