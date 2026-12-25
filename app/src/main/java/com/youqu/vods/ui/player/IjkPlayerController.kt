package com.youqu.vods.ui.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Surface
import tv.danmaku.ijk.media.player.IMediaPlayer
import tv.danmaku.ijk.media.player.IjkMediaPlayer

/**
 * IJKPlayer（FFmpeg 内核）封装。
 *
 * 优点：对没有 .m3u8 后缀、带防盗链跳转、非标准 HLS 的源兼容性更好；
 * 缺点：so 较旧，所以外层保留了 ExoPlayer 回退。
 *
 * 续播注意：IJK 在 onPrepared 里（尚未 start）直接 seekTo 会只出声音不出画面，
 * 必须先 start() 等首帧渲染出来（MEDIA_INFO_VIDEO_RENDERING_START）再 seek。
 */
class IjkPlayerController(
    private val context: Context,
    private val userAgent: String = UA,
) : PlaybackController {

    private var mp: IjkMediaPlayer? = null
    private var surface: Surface? = null
    private var pendingStartMs = 0L
    private var prepared = false
    private var wantPlay = true
    private var seekArmed = false
    private var firstFrame = false
    private var rescued = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val seekFallback = Runnable { performPendingSeek() }
    private val rescueRunnable = Runnable { rescueSurface() }
    private val firstFrameWatchdog = Runnable {
        if (!firstFrame && runCatching { mp?.isPlaying == true }.getOrDefault(false)) {
            onError?.invoke("画面渲染超时")
        }
    }

    override var onEnded: (() -> Unit)? = null
    override var onError: ((String) -> Unit)? = null
    override var onPrepared: (() -> Unit)? = null
    override var onFirstFrame: (() -> Unit)? = null

    override val positionMs: Long get() = runCatching { mp?.currentPosition ?: 0L }.getOrDefault(0L)
    override val durationMs: Long get() = runCatching { mp?.duration ?: 0L }.getOrDefault(0L)
    override val bufferedMs: Long
        get() {
            val d = durationMs
            return if (d > 0) (d * bufferedPercent / 100) else 0L
        }
    override val isPlaying: Boolean get() = runCatching { mp?.isPlaying ?: false }.getOrDefault(false)
    override val isBuffering: Boolean get() = buffering

    override val videoWidth: Int get() = runCatching { mp?.videoWidth ?: 0 }.getOrDefault(0)
    override val videoHeight: Int get() = runCatching { mp?.videoHeight ?: 0 }.getOrDefault(0)

    private var buffering = false
    private var bufferedPercent = 0

    override fun attachSurface(s: Surface?) {
        surface = s
        runCatching { mp?.setSurface(s) }
    }

    override fun prepare(url: String, startMs: Long) {
        release()
        pendingStartMs = startMs
        prepared = false
        firstFrame = false
        rescued = false
        seekArmed = false
        buffering = true
        bufferedPercent = 0
        val player = IjkMediaPlayer()
        applyOptions(player)
        player.setOnPreparedListener {
            prepared = true
            buffering = false
            onPrepared?.invoke()
            // 先播起来（拿到画面），续播的跳转等首帧出来再做
            if (wantPlay) runCatching { player.start() }
            if (pendingStartMs > 1_000L) {
                seekArmed = true
                mainHandler.postDelayed(seekFallback, 2_000)
            }
            // 兜底：5 秒还没出画面就重新挂一次 Surface；8 秒仍无画面则回退 ExoPlayer
            mainHandler.postDelayed(rescueRunnable, 5_000)
            mainHandler.postDelayed(firstFrameWatchdog, 8_000)
        }
        player.setOnCompletionListener { onEnded?.invoke() }
        player.setOnErrorListener { _, what, extra ->
            onError?.invoke("播放失败（ijk what=$what extra=$extra）")
            true
        }
        player.setOnInfoListener { _, what, _ ->
            when (what) {
                IMediaPlayer.MEDIA_INFO_BUFFERING_START -> buffering = true
                IMediaPlayer.MEDIA_INFO_BUFFERING_END -> buffering = false
                IMediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> {
                    buffering = false
                    if (!firstFrame) {
                        firstFrame = true
                        mainHandler.removeCallbacks(rescueRunnable)
                        mainHandler.removeCallbacks(firstFrameWatchdog)
                        onFirstFrame?.invoke()
                    }
                    // 首帧已出画面，此时再跳转不会黑屏
                    performPendingSeek()
                }
            }
            false
        }
        player.setOnSeekCompleteListener { buffering = false }
        player.setOnBufferingUpdateListener { _, percent -> bufferedPercent = percent }
        runCatching { player.setSurface(surface) }
        runCatching {
            player.setDataSource(context, Uri.parse(url), headers(url))
        }.onFailure { e ->
            onError?.invoke("无法打开播放地址：${e.message}")
            return
        }
        this.mp = player
        runCatching { player.prepareAsync() }.onFailure { e ->
            onError?.invoke("准备播放失败：${e.message}")
        }
    }

    override fun play() {
        wantPlay = true
        runCatching { mp?.start() }
    }

    override fun pause() {
        wantPlay = false
        runCatching { mp?.pause() }
    }

    override fun seekTo(ms: Long) {
        if (prepared && firstFrame) {
            runCatching { mp?.seekTo(ms) }
        } else {
            // 还没出画面就跳，先记下来等首帧（此时跳会黑屏）
            pendingStartMs = ms
            seekArmed = true
        }
    }

    override fun setSpeed(speed: Float) {
        runCatching { mp?.setSpeed(speed) }
    }

    override fun release() {
        mainHandler.removeCallbacks(seekFallback)
        mainHandler.removeCallbacks(rescueRunnable)
        mainHandler.removeCallbacks(firstFrameWatchdog)
        runCatching { mp?.setSurface(null) }
        runCatching { mp?.release() }
        mp = null
        prepared = false
        firstFrame = false
        seekArmed = false
    }

    /** 首帧出来后再执行续播跳转；太靠近结尾就不跳，免得一进来就播完切下一集 */
    private fun performPendingSeek() {
        if (!seekArmed) return
        seekArmed = false
        mainHandler.removeCallbacks(seekFallback)
        val p = mp ?: return
        val d = runCatching { p.duration }.getOrDefault(0L)
        val target = if (d > 5_000L) pendingStartMs.coerceIn(0L, d - 3_000L) else pendingStartMs
        if (target <= 1_000L) return
        runCatching {
            p.seekTo(target)
            buffering = true
        }
    }

    /** 长时间没有画面时的兜底：重新挂一次 Surface 触发重新渲染（只做一次） */
    private fun rescueSurface() {
        if (firstFrame || rescued) return
        val p = mp ?: return
        val s = surface ?: return
        rescued = true
        runCatching {
            p.setSurface(null)
            p.setSurface(s)
        }
    }

    private fun headers(url: String): Map<String, String> {
        val map = HashMap<String, String>()
        map["User-Agent"] = userAgent
        runCatching { Uri.parse(url) }.getOrNull()?.let { u ->
            val host = u.host
            if (!host.isNullOrBlank()) map["Referer"] = "${u.scheme}://$host/"
        }
        return map
    }

    private fun applyOptions(mp: IjkMediaPlayer) {
        mp.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec", 1L)          // 硬解
        mp.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec-auto-rotate", 0L)
        mp.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "opensles", 0L)            // 避免爆音
        mp.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "framedrop", 1L)
        mp.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "start-on-prepared", 0L)
        mp.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "reconnect", 1L)
        mp.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "http-detect-range-support", 0L)
        mp.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "analyzeduration", 1L)
        mp.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "analyzemaxduration", 100L)
        mp.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "flush_packets", 1L)
        mp.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "user_agent", userAgent)
        mp.setOption(
            IjkMediaPlayer.OPT_CATEGORY_FORMAT,
            "protocol_whitelist",
            "file,http,https,tcp,tls,udp,crypto,data",
        )
        mp.setOption(IjkMediaPlayer.OPT_CATEGORY_CODEC, "skip_loop_filter", 48L)
    }

    companion object {
        const val UA =
            "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"

        private var librariesLoaded = false

        /** 加载 so；失败（如 16KB 页面设备不兼容）返回 false，由上层回退 ExoPlayer */
        @Synchronized
        fun loadLibraries(): Boolean {
            if (librariesLoaded) return true
            return try {
                IjkMediaPlayer.loadLibrariesOnce(null)
                IjkMediaPlayer.native_profileBegin("libijkplayer.so")
                librariesLoaded = true
                true
            } catch (e: Throwable) {
                false
            }
        }
    }
}
