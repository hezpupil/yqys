package com.youqu.vods.ui.list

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

/** 列表页：分类浏览 + 显式翻页 */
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
    var error by mutableStateOf<String?>(null)
        private set

    private var loadJob: Job? = null
    private var loadedFor: String? = null

    /** 页面入口：跟随设置里选中的数据源；该源不可用则自动顺延 */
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

    fun selectCategory(typeId: String?) = goPage(1, typeId)

    fun goPage(target: Int, typeId: String? = selectedCategory) {
        val s = currentSource ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            goPageInternal(target, typeId)
        }
    }

    private suspend fun goPageInternal(target: Int, typeId: String?) {
        val s = currentSource ?: return
        val p = target.coerceIn(1, pageCount.coerceAtLeast(1))
        selectedCategory = typeId
        loading = true
        error = null
        try {
            val data = repo.list(s, typeId, p)
            page = data.page
            pageCount = data.pageCount
            items = data.items
        } catch (e: Exception) {
            error = "加载失败：${e.message}"
        } finally {
            loading = false
        }
    }

    fun prevPage() = goPage(page - 1)
    fun nextPage() = goPage(page + 1)
}
