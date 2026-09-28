package com.youqu.vods.ui.player

import android.content.Context
import android.view.Surface
import android.net.Uri
import tv.danmaku.ijk.media.player.IjkMediaPlayer
import tv.danmaku.ijk.media.player.IMediaPlayer

/**
 * IJKPlayer（FFmpeg 内核）封装。
 *
 * 优点：对没有 .m3u8 后缀、带防盗链跳转、非标准 HLS 的源兼容性更好；
 * 缺点：so 较旧，所以外层保留了 ExoPlayer 回退。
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

    override var onEnded: (() -> Unit)? = null
    override var onError: ((String) -> Unit)? = null
    override var onPrepared: (() -> Unit)? = null

    override val positionMs: Long get() = runCatching { mp?.currentPosition ?: 0L }.getOrDefault(0L)
    override val durationMs: Long get() = runCatching { mp?.duration ?: 0L }.getOrDefault(0L)
    override val bufferedMs: Long
        get() {
            val d = durationMs
            return if (d > 0) (d * bufferedPercent / 100) else 0L
        }
    override val isPlaying: Boolean get() = runCatching { mp?.isPlaying ?: false }.getOrDefault(false)
    override val isBuffering: Boolean get() = buffering

    private var buffering = false
    private var bufferedPercent = 0

    override fun attachSurface(s: Surface?) {
        surface = s
        runCatching { mp?.setSurface(s) }
    }

    override fun prepare(url: String, startMs: Long) {
        pendingStartMs = startMs
        prepared = false
        buffering = true
        bufferedPercent = 0
        val player = IjkMediaPlayer()
        applyOptions(player)
        player.setOnPreparedListener {
            prepared = true
            buffering = false
            // 续播：太靠近结尾就不跳了，否则一进来就播完自动切下一集
            if (pendingStartMs > 1_000L) {
                val d = runCatching { player.duration }.getOrDefault(0L)
                val target = if (d > 5_000L) pendingStartMs.coerceIn(0L, d - 3_000L) else pendingStartMs
                runCatching { player.seekTo(target) }
            }
            onPrepared?.invoke()
            if (wantPlay) runCatching { player.start() }
        }
        player.setOnCompletionListener { onEnded?.invoke() }
        player.setOnErrorListener { _, what, extra ->
            onError?.invoke("播放失败（ijk what=$what extra=$extra）")
            true
        }
        player.setOnInfoListener { _, what, extra ->
            when (what) {
                IMediaPlayer.MEDIA_INFO_BUFFERING_START -> buffering = true
                IMediaPlayer.MEDIA_INFO_BUFFERING_END -> buffering = false
                IMediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> buffering = false
            }
            false
        }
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
        if (prepared) runCatching { mp?.seekTo(ms) } else pendingStartMs = ms
    }

    override fun setSpeed(speed: Float) {
        runCatching { mp?.setSpeed(speed) }
    }

    override fun release() {
        runCatching { mp?.setSurface(null) }
        runCatching { mp?.release() }
        mp = null
        prepared = false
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
