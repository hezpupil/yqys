package com.youqu.vods.ui.detail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youqu.vods.data.local.FavoriteStore
import com.youqu.vods.data.local.HistoryStore
import com.youqu.vods.data.model.HistoryItem
import com.youqu.vods.data.model.VodDetail
import com.youqu.vods.data.repo.VodRepository
import kotlinx.coroutines.launch

class DetailViewModel(
    private val sourceId: String,
    private val vodId: String,
    private val repo: VodRepository,
    private val favStore: FavoriteStore,
    private val historyStore: HistoryStore,
) : ViewModel() {

    var detail by mutableStateOf<VodDetail?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    var isFavorite by mutableStateOf(false)
        private set

    init {
        load()
    }

    fun load() {
        loading = true
        error = null
        viewModelScope.launch {
            try {
                val s = repo.source(sourceId) ?: throw Exception("数据源不存在或已被删除")
                detail = repo.detail(s, vodId)
                isFavorite = favStore.isFavorite(sourceId, vodId)
            } catch (e: Exception) {
                error = e.message ?: e.toString()
            } finally {
                loading = false
            }
        }
    }

    fun toggleFavorite() {
        val d = detail ?: return
        isFavorite = favStore.toggle(d.sourceId, d.vodId, d.name, d.pic, d.remarks)
    }

    /** 起播前写入一条"刚开始看"的历史，播放器会持续更新进度 */
    fun touchHistory(groupIndex: Int, episodeIndex: Int) {
        val d = detail ?: return
        val ep = d.groups.getOrNull(groupIndex)?.episodes?.getOrNull(episodeIndex) ?: return
        historyStore.upsert(
            HistoryItem(
                sourceId = d.sourceId,
                vodId = d.vodId,
                name = d.name,
                pic = d.pic,
                remarks = d.remarks,
                groupIndex = groupIndex,
                episodeIndex = episodeIndex,
                episodeName = ep.name,
                positionMs = 0,
                durationMs = 0,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    fun history() = historyStore.find(sourceId, vodId)
}
