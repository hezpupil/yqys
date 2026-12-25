package com.youqu.vods.data.repo

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.youqu.vods.data.model.VodSource
import com.youqu.vods.data.remote.VodApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 单个数据源的探测结果：是否可用 + 往返耗时（毫秒） */
data class ProbeResult(
    val ok: Boolean,
    val latencyMs: Long? = null,
)

/**
 * 数据源可用性探测与测速。
 *
 * - 结果缓存在内存：进入设置/数据源列表不会重复测速；
 * - 监听默认网络变化（Wi-Fi ↔ 流量、断网重连），仅网络变化时清空并重测；
 * - 右上角刷新按钮可强制重测。
 */
class SourceHealth(
    private val api: VodApi,
    context: Context,
) {
    private val _results = MutableStateFlow<Map<String, ProbeResult>>(emptyMap())
    val results: StateFlow<Map<String, ProbeResult>> = _results.asStateFlow()

    private val _status = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val status: StateFlow<Map<String, Boolean>> = _status.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    /** 网络变化回调：由 AppContainer 接管，清空分类缓存并后台重新测速 */
    var onNetworkChange: (() -> Unit)? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastNetwork: String? = null
    /** 用户手动选中的源：即使此前测速失败，也优先尝试一次再顺延 */
    @Volatile
    private var explicitPick: String? = null
    private val debounce = Runnable {
        _results.value = emptyMap()
        _status.value = emptyMap()
        explicitPick = null
        onNetworkChange?.invoke()
    }

    init {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        // 记录当前网络，避免注册回调时系统立即回调 onAvailable 造成误判重测
        lastNetwork = runCatching { cm?.activeNetwork?.toString() }.getOrNull()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = notifyNetwork(network.toString())
            override fun onLost(network: Network) = notifyNetwork(null)
        }
        runCatching { cm?.registerDefaultNetworkCallback(callback) }
    }

    private fun notifyNetwork(key: String?) {
        if (key == lastNetwork) return
        lastNetwork = key
        mainHandler.removeCallbacks(debounce)
        mainHandler.postDelayed(debounce, 600)
    }

    private fun setResult(id: String, ok: Boolean, latencyMs: Long?) {
        _results.value = _results.value + (id to ProbeResult(ok, latencyMs))
        _status.value = _status.value + (id to ok)
    }

    /** 并发探测所有启用源；已有缓存且非 force 时直接返回，不重复测速 */
    suspend fun checkAll(sources: List<VodSource>, force: Boolean = false) {
        if (_checking.value) return
        if (!force && _results.value.isNotEmpty()) return
        _checking.value = true
        try {
            coroutineScope {
                sources.filter { it.enabled }.map { s ->
                    async {
                        val start = SystemClock.elapsedRealtime()
                        val ok = runCatching {
                            api.videos(s, null, 1, com.youqu.vods.data.model.VodFilter(), 6)
                                .items.isNotEmpty()
                        }.getOrDefault(false)
                        val ms = SystemClock.elapsedRealtime() - start
                        setResult(s.id, ok, if (ok) ms else null)
                    }
                }.awaitAll()
            }
        } finally {
            _checking.value = false
        }
    }

    /** 记录用户手动选择的源（列表点击切换时调用） */
    fun markPicked(id: String) {
        explicitPick = id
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
        setResult(id, false, null)
    }

    /** 实际请求成功时纠正为可用 */
    fun markGood(id: String) {
        val ms = _results.value[id]?.latencyMs
        setResult(id, true, ms)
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
        // 用户手动点击选中的源（哪怕测速失败）优先尝试一次，再顺延到其它可用源
        if (current != null && current.id == explicitPick) add(current)
        if (current != null && good.any { it.id == current.id }) add(current)
        good.forEach(::add)
        if (current != null) add(current)
        enabled.forEach(::add)
        return out
    }
}
