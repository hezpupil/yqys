package com.youqu.vods.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youqu.vods.data.local.SourceStore
import com.youqu.vods.data.model.Category
import com.youqu.vods.data.model.VodItem
import com.youqu.vods.data.model.VodSource
import com.youqu.vods.data.repo.SourceHealth
import com.youqu.vods.data.repo.VodRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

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
    var selectedCategory by mutableStateOf<String?>(null)
        private set
    var items by mutableStateOf<List<VodItem>>(emptyList())
        private set
    var page by mutableIntStateOf(1)
        private set
    var pageCount by mutableIntStateOf(1)
        private set
    var loading by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var loadJob: Job? = null
    private var loadedFor: String? = null

    /**
     * 页面入口：保证首页展示的是「设置里选中的、且当前能正常请求」的数据源首页资源。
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
                    val (cats, firstPage) = repo.home(s)
                    categories = cats
                    selectedCategory = null
                    page = firstPage.page
                    pageCount = firstPage.pageCount
                    items = firstPage.items
                    currentSource = s
                    health.markGood(s.id)
                    loadedFor = s.id
                    if (current?.id != s.id) sourceStore.setCurrent(s.id)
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

    fun selectCategory(typeId: String?) {
        val s = currentSource ?: return
        selectedCategory = typeId
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            loading = true
            error = null
            try {
                val p = repo.list(s, typeId, 1)
                page = 1
                pageCount = p.pageCount
                items = p.items
            } catch (e: Exception) {
                error = "加载失败：${e.message}"
                items = emptyList()
            } finally {
                loading = false
            }
        }
    }

    fun loadMore() {
        val s = currentSource ?: return
        if (loading || loadingMore) return
        if (page >= pageCount) return
        loadingMore = true
        viewModelScope.launch {
            try {
                val p = repo.list(s, selectedCategory, page + 1)
                page = p.page
                pageCount = p.pageCount
                items = items + p.items
            } catch (_: Exception) {
                // 加载更多失败静默，用户可重试
            } finally {
                loadingMore = false
            }
        }
    }
}
