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
import com.youqu.vods.data.repo.VodRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 列表页：分类浏览 + 显式翻页 */
class ListViewModel(
    private val repo: VodRepository,
    private val sourceStore: SourceStore,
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

    init {
        refresh()
    }

    fun refresh() {
        val s = sourceStore.current() ?: run {
            sources = sourceStore.sources.value
            currentSource = null
            return
        }
        sources = sourceStore.sources.value
        currentSource = s
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            loading = true
            error = null
            try {
                val (cats, firstPage) = repo.home(s)
                categories = cats
                selectedCategory = null
                page = firstPage.page
                pageCount = firstPage.pageCount
                items = firstPage.items
            } catch (e: Exception) {
                error = "加载失败：${e.message}"
                items = emptyList()
            } finally {
                loading = false
            }
        }
    }

    fun selectSource(id: String) {
        sourceStore.setCurrent(id)
        refresh()
    }

    fun selectCategory(typeId: String?) = goPage(1, typeId)

    fun goPage(target: Int, typeId: String? = selectedCategory) {
        val s = currentSource ?: return
        val p = target.coerceIn(1, pageCount.coerceAtLeast(1))
        selectedCategory = typeId
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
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
    }

    fun prevPage() = goPage(page - 1)
    fun nextPage() = goPage(page + 1)
}
