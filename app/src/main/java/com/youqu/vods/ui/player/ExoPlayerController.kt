package com.youqu.vods.ui.player

import android.content.Context
import android.view.Surface
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

/**
 * ExoPlayer（media3）封装：作为 IJK 不可用/播放失败时的回退内核。
 * m3u8 地址常无后缀，必须显式声明 MIME，否则会黑屏。
 */
class ExoPlayerController(context: Context) : PlaybackController {

    private val player = run {
        val ds = DefaultHttpDataSource.Factory()
            .setUserAgent(IjkPlayerController.UA)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(25_000)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 2_000, 5_000)
            .build()
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(ds))
            .setLoadControl(loadControl)
            .build()
    }

    private var surface: Surface? = null
    private var pendingStartMs = 0L
    private var prepared = false

    override var onEnded: (() -> Unit)? = null
    override var onError: ((String) -> Unit)? = null
    override var onPrepared: (() -> Unit)? = null
    override var onFirstFrame: (() -> Unit)? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_READY -> {
                        if (!prepared) {
                            prepared = true
                            onPrepared?.invoke()
                            // 兜底：初始位置没生效就在这里补一次跳转
                            if (pendingStartMs > 1_000L && player.currentPosition <= 1_000L) {
                                runCatching { player.seekTo(pendingStartMs) }
                            }
                        }
                    }

                    Player.STATE_ENDED -> onEnded?.invoke()
                    else -> Unit
                }
            }

            override fun onRenderedFirstFrame() {
                onFirstFrame?.invoke()
            }

            override fun onPlayerError(err: PlaybackException) {
                onError?.invoke("${err.errorCodeName}：${err.message ?: "播放失败"}")
            }
        })
    }

    override val positionMs: Long get() = runCatching { player.currentPosition }.getOrDefault(0L)
    override val durationMs: Long get() = runCatching { player.duration }.getOrDefault(0L).let { if (it < 0) 0L else it }
    override val bufferedMs: Long
        get() = runCatching { player.bufferedPosition }.getOrDefault(0L)
    override val isPlaying: Boolean get() = runCatching { player.isPlaying }.getOrDefault(false)
    override val isBuffering: Boolean
        get() = runCatching { player.playbackState == Player.STATE_BUFFERING }.getOrDefault(false)

    override val videoWidth: Int
        get() = runCatching {
            val f = player.videoFormat ?: return@runCatching 0
            if (f.rotationDegrees == 90 || f.rotationDegrees == 270) f.height else f.width
        }.getOrDefault(0)

    override val videoHeight: Int
        get() = runCatching {
            val f = player.videoFormat ?: return@runCatching 0
            if (f.rotationDegrees == 90 || f.rotationDegrees == 270) f.width else f.height
        }.getOrDefault(0)

    override fun attachSurface(s: Surface?) {
        surface = s
        runCatching { player.setVideoSurface(s) }
    }

    override fun prepare(url: String, startMs: Long) {
        pendingStartMs = startMs
        prepared = false
        val mime = if (url.lowercase().substringBefore("?").endsWith(".mp4")) {
            MimeTypes.VIDEO_MP4
        } else {
            MimeTypes.APPLICATION_M3U8
        }
        val item = MediaItem.Builder()
            .setUri(url)
            .setMimeType(mime)
            .build()
        player.setMediaItem(item, startMs)
        player.setVideoSurface(surface)
        player.prepare()
        player.playWhenReady = true
    }

    override fun play() {
        player.playWhenReady = true
        runCatching { player.play() }
    }

    override fun pause() {
        runCatching { player.pause() }
        player.playWhenReady = false
    }

    override fun seekTo(ms: Long) {
        if (prepared) runCatching { player.seekTo(ms) } else pendingStartMs = ms
    }

    override fun setSpeed(speed: Float) {
        runCatching { player.setPlaybackSpeed(speed) }
    }

    override fun release() {
        runCatching { player.setVideoSurface(null) }
        runCatching { player.release() }
    }
}
