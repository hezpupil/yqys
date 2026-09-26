package com.youqu.vods.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youqu.vods.data.local.HistoryStore
import com.youqu.vods.data.model.HistoryItem
import com.youqu.vods.data.model.VodDetail
import com.youqu.vods.data.repo.VodRepository
import kotlinx.coroutines.launch

class PlayerViewModel(
    private val sourceId: String,
    private val vodId: String,
    startGroup: Int,
    startEpisode: Int,
    private val repo: VodRepository,
    private val historyStore: HistoryStore,
) : ViewModel() {

    var detail by mutableStateOf<VodDetail?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    var groupIndex by mutableIntStateOf(startGroup)
        private set
    var episodeIndex by mutableIntStateOf(startEpisode)
        private set

    /** 是否需要从历史进度续播 */
    var resumePositionMs by mutableStateOf(0L)
        private set

    init {
        load(startGroup, startEpisode)
    }

    fun load(g: Int, e: Int) {
        groupIndex = g
        episodeIndex = e
        loading = true
        error = null
        viewModelScope.launch {
            try {
                val s = repo.source(sourceId) ?: throw Exception("数据源不存在或已被删除")
                detail = repo.detail(s, vodId)
                val h = historyStore.find(sourceId, vodId)
                resumePositionMs = if (h != null && h.groupIndex == g && h.episodeIndex == e) {
                    h.positionMs
                } else 0L
            } catch (e: Exception) {
                error = e.message ?: e.toString()
            } finally {
                loading = false
            }
        }
    }

    fun switchEpisode(g: Int, e: Int) {
        if (g == groupIndex && e == episodeIndex) return
        resumePositionMs = 0L
        load(g, e)
    }

    fun saveProgress(positionMs: Long, durationMs: Long) {
        val d = detail ?: return
        val ep = d.groups.getOrNull(groupIndex)?.episodes?.getOrNull(episodeIndex) ?: return
        if (positionMs <= 0) return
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
                positionMs = positionMs,
                durationMs = durationMs,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    fun currentUrl(): String? =
        detail?.groups?.getOrNull(groupIndex)?.episodes?.getOrNull(episodeIndex)?.url

    fun currentEpisodeName(): String? =
        detail?.groups?.getOrNull(groupIndex)?.episodes?.getOrNull(episodeIndex)?.name

    /** 自动连播下一集 */
    fun nextEpisodeOrNull(): Pair<Int, Int>? {
        val d = detail ?: return null
        val g = d.groups.getOrNull(groupIndex) ?: return null
        if (episodeIndex + 1 < g.episodes.size) return groupIndex to (episodeIndex + 1)
        return null
    }
}
