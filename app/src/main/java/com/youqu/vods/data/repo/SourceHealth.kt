package com.youqu.vods.data.repo

import com.youqu.vods.data.model.VodSource
import com.youqu.vods.data.remote.MacCmsApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 数据源可用性探测：启动/进入设置页时逐源请求 ac=list 第 1 页。
 * 结果只保存在内存（StateFlow），不落盘 —— 「仅供本次打开」有效；
 * 下次启动会重新检测。
 */
class SourceHealth(private val api: MacCmsApi) {

    private val _status = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val status: StateFlow<Map<String, Boolean>> = _status.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    /** 并发探测所有启用源；每个源独立成功/失败，互不影响；force=true 可强制重测 */
    suspend fun checkAll(sources: List<VodSource>, force: Boolean = false) {
        if (_checking.value) return
        if (!force && _status.value.isNotEmpty()) return
        _checking.value = true
        try {
            coroutineScope {
                sources.filter { it.enabled }.map { s ->
                    async {
                        val ok = runCatching {
                            api.list(s, null, 1).items.isNotEmpty()
                        }.getOrDefault(false)
                        _status.value = _status.value + (s.id to ok)
                    }
                }.awaitAll()
            }
        } finally {
            _checking.value = false
        }
    }

    /** 未检测过的源默认显示；已检测为不可用的隐藏 */
    fun usable(sources: List<VodSource>): List<VodSource> {
        val m = _status.value
        return sources.filter { m[it.id] != false }
    }

    fun hiddenCount(sources: List<VodSource>): Int = sources.size - usable(sources).size

    fun isKnownBad(id: String): Boolean = _status.value[id] == false

    /** 实际请求失败时立即标记为不可用（首页据此自动顺延到下一个源） */
    fun markBad(id: String) {
        _status.value = _status.value + (id to false)
    }

    /** 实际请求成功时纠正为可用 */
    fun markGood(id: String) {
        _status.value = _status.value + (id to true)
    }

    /**
     * 请求优先级排序：当前源（若未判定不可用）→ 其它可用源 → 当前源 → 其余源。
     * 供首页 / 列表页在「当前源请求失败」时自动顺延使用。
     */
    fun ordered(enabled: List<VodSource>, current: VodSource?): List<VodSource> {
        val out = ArrayList<VodSource>(enabled.size)
        fun add(s: VodSource) {
            if (out.none { it.id == s.id }) out.add(s)
        }
        val good = enabled.filter { !isKnownBad(it.id) }
        if (current != null && good.any { it.id == current.id }) add(current)
        good.forEach(::add)
        if (current != null) add(current)
        enabled.forEach(::add)
        return out
    }
}
