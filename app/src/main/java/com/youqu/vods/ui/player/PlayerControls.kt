package com.youqu.vods.ui.player

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youqu.vods.ui.theme.AppTokens
import kotlin.math.abs

/** 可选倍速（别用 floatArrayOf，本工具链下 indexOf 会 unresolved） */
private val SPEEDS: List<Float> = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

private const val MODE_NONE = 0
private const val MODE_SEEK = 1
private const val MODE_BRIGHT = 2
private const val MODE_VOLUME = 3

/** 整屏拖动一次最多快进/快退的幅度 */
private const val SEEK_SPAN_MS = 120_000L
private const val DOUBLE_TAP_SEEK_MS = 10_000L

/**
 * 手势层：
 * - 横向拖动：快进/快退（带时间提示）
 * - 左半屏纵向拖动：亮度；右半屏纵向拖动：音量
 * - 单击：显示/隐藏控制条
 * - 双击：左半屏 -10s，右半屏 +10s
 */
@Composable
fun PlayerGestureLayer(
    controller: PlaybackController?,
    onSeek: (Long) -> Unit,
    onToggleControls: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    val audio = remember(ctx) { ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }

    var hint by remember { mutableStateOf<String?>(null) }
    var mode by remember { mutableIntStateOf(MODE_NONE) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var basePos by remember { mutableLongStateOf(0L) }
    var targetPos by remember { mutableLongStateOf(0L) }
    var startX by remember { mutableFloatStateOf(0f) }
    var startBrightness by remember { mutableFloatStateOf(-1f) }
    var startVolume by remember { mutableIntStateOf(-1) }
    var lastDragEndAt by remember { mutableLongStateOf(0L) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(controller) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val c = controller
                        if (c == null) {
                            mode = MODE_NONE
                        } else {
                            dragX = 0f
                            basePos = c.positionMs
                            targetPos = basePos
                            startX = offset.x
                            startBrightness = activity?.window?.attributes?.screenBrightness ?: -1f
                            startVolume = audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: -1
                            mode = MODE_NONE
                            hint = null
                        }
                    },
                    onDrag = { _, delta ->
                        val c = controller ?: return@detectDragGestures
                        val w = size.width.coerceAtLeast(1)
                        if (mode == MODE_NONE) {
                            mode = if (abs(delta.x) > abs(delta.y) * 1.2f) {
                                MODE_SEEK
                            } else if (startX < w / 2f) {
                                MODE_BRIGHT
                            } else {
                                MODE_VOLUME
                            }
                        }
                        when (mode) {
                            MODE_SEEK -> {
                                dragX += delta.x
                                val dur = c.durationMs.coerceAtLeast(1L)
                                val deltaMs = (dragX / w.toFloat()) * SEEK_SPAN_MS
                                targetPos = (basePos + deltaMs.toLong()).coerceIn(0L, dur)
                                val diff = targetPos - basePos
                                hint = "${if (diff >= 0) "+" else "-"}${formatMs(abs(diff))}\n" +
                                    "${formatMs(targetPos)} / ${formatMs(dur)}"
                            }

                            MODE_BRIGHT -> {
                                val act = activity ?: return@detectDragGestures
                                val base = if (startBrightness < 0f) 0.5f else startBrightness
                                val v = (base + (-delta.y) / 600f).coerceIn(0.05f, 1f)
                                val lp = act.window.attributes
                                lp.screenBrightness = v
                                act.window.attributes = lp
                                hint = "亮度 ${(v * 100).toInt()}%"
                            }

                            MODE_VOLUME -> {
                                val am = audio ?: return@detectDragGestures
                                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                val base = if (startVolume < 0) {
                                    am.getStreamVolume(AudioManager.STREAM_MUSIC)
                                } else {
                                    startVolume
                                }
                                val v = (base + (-delta.y) / 40f).toInt().coerceIn(0, max)
                                am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                                hint = "音量 $v / $max"
                            }
                        }
                    },
                    onDragEnd = {
                        if (mode == MODE_SEEK) onSeek(targetPos)
                        lastDragEndAt = System.currentTimeMillis()
                        mode = MODE_NONE
                        hint = null
                    },
                    onDragCancel = {
                        lastDragEndAt = System.currentTimeMillis()
                        mode = MODE_NONE
                        hint = null
                    },
                )
            }
            .pointerInput(controller) {
                detectTapGestures(
                    onTap = {
                        if (System.currentTimeMillis() - lastDragEndAt > 350) onToggleControls()
                    },
                    onDoubleTap = { offset ->
                        val c = controller ?: return@detectTapGestures
                        val dur = c.durationMs.coerceAtLeast(1L)
                        val delta = if (offset.x < size.width / 2f) {
                            -DOUBLE_TAP_SEEK_MS
                        } else {
                            DOUBLE_TAP_SEEK_MS
                        }
                        val target = (c.positionMs + delta).coerceIn(0L, dur)
                        onSeek(target)
                        hint = "${if (delta >= 0) "+" else "-"}${formatMs(abs(delta))}\n${formatMs(target)} / ${formatMs(dur)}"
                    },
                )
            },
    ) {
        if (hint != null) {
            Surface(
                color = Color(0xCC000000),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Text(
                    text = hint ?: "",
                    color = Color.White,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                )
            }
        }
    }
}

/** 底部控制条 + 顶部标题栏（自动隐藏） */
@Composable
fun PlayerControlOverlay(
    title: String,
    episodeName: String?,
    fullscreen: Boolean,
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    speed: Float,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSpeed: (Float) -> Unit,
    onToggleFullscreen: () -> Unit,
) {
    var speedMenu by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }

    val dur = durationMs.coerceAtLeast(0L)
    val progress = if (dur > 0) positionMs.coerceIn(0L, dur).toFloat() / dur.toFloat() else 0f
    val buffered = if (dur > 0) bufferedMs.coerceIn(0L, dur).toFloat() / dur.toFloat() else 0f
    val shown = if (dragging) dragValue else progress

    Box(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xAA000000), Color.Transparent)))
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = if (fullscreen) "退出全屏" else "返回",
                    tint = Color.White,
                )
            }
            Text(
                text = if (episodeName.isNullOrBlank()) title else "$title · $episodeName",
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${speed}x",
                color = AppTokens.Accent,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = Modifier
                    .clickable { speedMenu = true }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
            DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                SPEEDS.forEach { s ->
                    DropdownMenuItem(
                        text = { Text("${s}x") },
                        onClick = {
                            speedMenu = false
                            onSpeed(s)
                        },
                    )
                }
            }
            IconButton(onClick = onToggleFullscreen) {
                Icon(
                    imageVector = if (fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = if (fullscreen) "退出全屏" else "全屏",
                    tint = Color.White,
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onTogglePlay) {
                    Icon(
                        imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playing) "暂停" else "播放",
                        tint = Color.White,
                    )
                }
                Text(
                    text = formatMs(positionMs),
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                )
                Spacer(Modifier.width(6.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color(0x55FFFFFF), CircleShape),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(buffered.coerceIn(0f, 1f))
                            .height(3.dp)
                            .background(Color(0x99FFFFFF), CircleShape),
                    )
                    Slider(
                        value = shown.coerceIn(0f, 1f),
                        onValueChange = { v ->
                            dragging = true
                            dragValue = v
                        },
                        onValueChangeFinished = {
                            dragging = false
                            if (dur > 0) onSeek((dragValue * dur).toLong())
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = AppTokens.Accent,
                            activeTrackColor = AppTokens.Accent,
                            inactiveTrackColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = formatMs(dur),
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

/** 暂停时的居中大播放按钮 */
@Composable
fun CenterPlayButton(playing: Boolean, onClick: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(
            color = Color(0xCC16A34A),
            shape = CircleShape,
            modifier = Modifier
                .size(60.dp)
                .clickable(onClick = onClick),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

@Composable
fun BufferingIndicator() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            color = AppTokens.Accent,
            modifier = Modifier.size(36.dp),
            strokeWidth = 3.dp,
        )
    }
}

fun formatMs(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
