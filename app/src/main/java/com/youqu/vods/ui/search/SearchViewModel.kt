package com.youqu.vods.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youqu.vods.data.repo.VodRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

class SearchViewModel(private val repo: VodRepository) : ViewModel() {

    var query by mutableStateOf("")
    var searching by mutableStateOf(false)
        private set

    /** 每个源一条结果，先完成的先显示 */
    var results by mutableStateOf<List<VodRepository.SourceResult>>(emptyList())
        private set

    private var job: Job? = null

    fun search() {
        val kw = query.trim()
        if (kw.isEmpty()) return
        job?.cancel()
        results = emptyList()
        searching = true
        job = viewModelScope.launch {
            repo.allSources().filter { it.enabled }.map { s ->
                launch {
                    val r = try {
                        VodRepository.SourceResult(s, repo.search(s, kw), null)
                    } catch (e: Exception) {
                        VodRepository.SourceResult(s, com.youqu.vods.data.model.PageData(), e.message ?: e.toString())
                    }
                    // 失败的源不展示，避免红色报错提示；无结果的源也不占位
                    if (r.error == null && r.page.items.isNotEmpty()) {
                        results = results + r
                    }
                }
            }.joinAll()
            searching = false
        }
    }
}
