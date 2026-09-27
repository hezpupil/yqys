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

    /** 并发探测所有启用源；每个源独立成功/失败，互不影响 */
    suspend fun checkAll(sources: List<VodSource>) {
        if (_checking.value) return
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
}
