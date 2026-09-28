package com.youqu.vods.ui.player

import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/** 播放内核：IJK（FFmpeg）优先，失败自动回退 ExoPlayer */
enum class PlayerEngine(val code: Int, val label: String) {
    IJK(0, "IJKPlayer（FFmpeg）"),
    EXO(1, "ExoPlayer"),
    ;

    companion object {
        fun of(code: Int): PlayerEngine = entries.firstOrNull { it.code == code } ?: IJK
        fun other(e: PlayerEngine): PlayerEngine = if (e == IJK) EXO else IJK
    }
}

/**
 * 双内核统一接口：控制层与手势只依赖它，不关心底层是 IJK 还是 Exo。
 * 位置/时长等由 UI 定时轮询（IJK 没有进度回调），所以都是普通只读属性。
 */
interface PlaybackController {
    val positionMs: Long
    val durationMs: Long
    /** 已缓冲到的位置（毫秒），用于进度条缓冲底色 */
    val bufferedMs: Long
    val isPlaying: Boolean
    val isBuffering: Boolean

    var onEnded: (() -> Unit)?
    var onError: ((String) -> Unit)?
    /** 首帧渲染出来（用于隐藏封面/转圈） */
    var onPrepared: (() -> Unit)?

    fun attachSurface(surface: Surface?)
    fun prepare(url: String, startMs: Long)
    fun play()
    fun pause()
    fun seekTo(ms: Long)
    fun setSpeed(speed: Float)
    fun release()
}

/** 两个内核共用的渲染层：TextureView（避免 SurfaceView 在 Compose 里的黑帧/层级问题） */
@Composable
fun PlayerSurface(controller: PlaybackController?, modifier: Modifier = Modifier) {
    val current = rememberUpdatedState(controller)
    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                        current.value?.attachSurface(Surface(st))
                    }

                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit

                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        current.value?.attachSurface(null)
                        return true
                    }
                }
            }
        },
        update = { tv ->
            if (tv.isAvailable) {
                current.value?.attachSurface(Surface(tv.surfaceTexture))
            }
        },
        modifier = modifier,
    )
}

/** 播放器状态（UI 每 400ms 轮询一次刷新） */
data class PlaybackSnapshot(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val playing: Boolean = false,
    val buffering: Boolean = false,
)
