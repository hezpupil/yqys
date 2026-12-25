package com.youqu.vods.ui.player

import android.content.Context
import android.graphics.Matrix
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

    /** 视频原始宽高（保持比例用，未就绪为 0） */
    val videoWidth: Int
    val videoHeight: Int

    var onEnded: (() -> Unit)?
    var onError: ((String) -> Unit)?
    /** 播放器就绪（可以开始解码） */
    var onPrepared: (() -> Unit)?
    /** 第一帧真正画出来了（用于隐藏转圈，避免"有声音没画面"时不提示） */
    var onFirstFrame: (() -> Unit)?

    fun attachSurface(surface: Surface?)
    fun prepare(url: String, startMs: Long)
    fun play()
    fun pause()
    fun seekTo(ms: Long)
    fun setSpeed(speed: Float)
    fun release()
}

/**
 * 渲染层：TextureView（避免 SurfaceView 在 Compose 里的黑帧/层级问题）。
 * 画面按视频原始比例缩放居中（fit center，留黑边），不做拉伸。
 */
@Composable
fun PlayerSurface(
    controller: PlaybackController?,
    videoWidth: Int = 0,
    videoHeight: Int = 0,
    modifier: Modifier = Modifier,
) {
    val current = rememberUpdatedState(controller)
    AndroidView(
        factory = { ctx ->
            FitTextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                        rebind(current.value, st)
                    }

                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit

                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        current.value?.attachSurface(null)
                        releaseSurface()
                        return true
                    }
                }
            }
        },
        update = { tv ->
            tv.setVideoSize(videoWidth, videoHeight)
            // 详情异步加载完成（controller 由 null 变为非 null）或切换内核时，
            // 必须把已存在的 Surface 重新挂给新 controller，否则进度在走但画面一直黑屏
            val c = current.value
            if (tv.isAvailable && (tv.attachedController !== c || tv.surface == null)) {
                tv.surfaceTexture?.let { st -> tv.rebind(c, st) }
            }
        },
        modifier = modifier,
    )
}

/** 复用同一个 SurfaceTexture 的 Surface，避免反复 release/create 导致黑屏 */
private fun FitTextureView.rebind(c: PlaybackController?, st: SurfaceTexture) {
    val s = surface ?: Surface(st).also { surface = it }
    attachedController = c
    c?.attachSurface(s)
}

private fun FitTextureView.releaseSurface() {
    surface?.let { runCatching { it.release() } }
    surface = null
    attachedController = null
}

/**
 * 按视频原始比例缩放的 TextureView：
 * 默认 TextureView 会把画面拉满整个 View（导致变形），
 * 这里用 transform 做 fit-center，多余区域留黑边。
 */
private class FitTextureView(context: Context) : TextureView(context) {

    var surface: Surface? = null
    var attachedController: PlaybackController? = null

    private var vWidth = 0
    private var vHeight = 0

    fun setVideoSize(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        if (w == vWidth && h == vHeight) return
        vWidth = w
        vHeight = h
        applyFit()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyFit()
    }

    private fun applyFit() {
        val vw = vWidth
        val vh = vHeight
        if (vw <= 0 || vh <= 0 || width <= 0 || height <= 0) {
            setTransform(null)
            return
        }
        // 画面默认被拉满 View，所以缩放系数是「目标显示尺寸 / View 尺寸」
        val scale = minOf(width.toFloat() / vw.toFloat(), height.toFloat() / vh.toFloat())
        val sx = scale * vw.toFloat() / width.toFloat()
        val sy = scale * vh.toFloat() / height.toFloat()
        if (sx > 0.995f && sx < 1.005f && sy > 0.995f && sy < 1.005f) {
            setTransform(null)
            return
        }
        val m = Matrix()
        m.setScale(sx, sy, width / 2f, height / 2f)
        setTransform(m)
    }
}

/** 播放器状态（UI 每 400ms 轮询一次刷新） */
data class PlaybackSnapshot(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
)
