package com.youqu.vods.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.youqu.vods.data.model.VodDetail
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.ErrorBox
import com.youqu.vods.ui.components.LoadingBox
import com.youqu.vods.ui.theme.AppTokens
import com.youqu.vods.ui.theme.LocalAppDark
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(
    sourceId: String,
    vodId: String,
    startGroup: Int,
    startEpisode: Int,
    onBack: () -> Unit,
    vm: PlayerViewModel = viewModel(
        key = "player_${sourceId}_$vodId",
        factory = viewModelFactory {
            initializer {
                PlayerViewModel(
                    sourceId, vodId, startGroup, startEpisode,
                    AppGraph.container.repo,
                    AppGraph.container.historyStore,
                )
            }
        },
    ),
) {
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    val settings = AppGraph.container.settings
    val preferredEngine by settings.playerEngine.collectAsStateWithLifecycle()

    var engine by remember { mutableStateOf(PlayerEngine.of(preferredEngine)) }
    var fallbackDone by remember { mutableStateOf(false) }
    var retryKey by remember { mutableIntStateOf(0) }
    var controller by remember { mutableStateOf<PlaybackController?>(null) }
    var playError by remember { mutableStateOf<String?>(null) }
    var prepared by remember { mutableStateOf(false) }
    var firstFrame by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var speed by remember { mutableFloatStateOf(1f) }
    var snap by remember { mutableStateOf(PlaybackSnapshot()) }

    val d = vm.detail
    val url = vm.currentUrl()
    val startMs = vm.resumePositionMs
    val episodeName = vm.currentEpisodeName()
    val controllerRef = rememberUpdatedState(controller)

    // 创建 / 释放内核：切集或换内核都重建实例（IJK 切集重建最稳）
    DisposableEffect(engine, url, retryKey) {
        if (url.isNullOrBlank()) {
            onDispose { }
        } else {
            playError = null
            prepared = false
            firstFrame = false
            val c = createController(ctx, engine)
            if (c == null) {
                if (engine == PlayerEngine.IJK && !fallbackDone) {
                    fallbackDone = true
                    engine = PlayerEngine.EXO
                } else {
                    playError = "播放器内核不可用，可到设置里切换内核"
                }
                onDispose { }
            } else {
                c.onPrepared = { prepared = true }
                c.onFirstFrame = { firstFrame = true }
                c.onEnded = {
                    vm.nextEpisodeOrNull()?.let { (g, e) -> vm.switchEpisode(g, e) }
                }
                c.onError = { msg ->
                    if (engine == PlayerEngine.IJK && !fallbackDone) {
                        fallbackDone = true
                        engine = PlayerEngine.EXO
                    } else {
                        playError = msg
                    }
                }
                c.prepare(url, startMs)
                controller = c
                onDispose {
                    vm.saveProgress(c.positionMs, c.durationMs)
                    c.release()
                    if (controllerRef.value === c) controller = null
                }
            }
        }
    }

    // 进度/状态轮询（IJK 没有进度回调）+ 每约 5 秒存一次进度
    LaunchedEffect(controller) {
        var ticks = 0
        while (true) {
            delay(400)
            val c = controller ?: continue
            snap = PlaybackSnapshot(
                positionMs = c.positionMs,
                durationMs = c.durationMs,
                bufferedMs = c.bufferedMs,
                playing = c.isPlaying,
                buffering = c.isBuffering,
                videoWidth = c.videoWidth,
                videoHeight = c.videoHeight,
            )
            ticks++
            if (ticks % 12 == 0) vm.saveProgress(c.positionMs, c.durationMs)
        }
    }

    // 控制条 4 秒后自动隐藏
    LaunchedEffect(controlsVisible, snap.playing) {
        if (controlsVisible && snap.playing) {
            delay(4_000)
            controlsVisible = false
        }
    }

    // 续播提示
    var showResumeHint by remember { mutableStateOf(false) }
    LaunchedEffect(startMs, url) {
        showResumeHint = startMs > 3_000L
        if (startMs > 3_000L) {
            delay(5_000)
            showResumeHint = false
        }
    }

    // 全屏 / 横屏：沉浸式 + 内容绘制到系统栏下面（否则系统栏那条会露出白底，很难看）
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val immersive = fullscreen || isLandscape

    DisposableEffect(immersive, fullscreen, activity) {
        val act = activity
        if (act == null) {
            onDispose { }
        } else {
            act.requestedOrientation = if (fullscreen) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            val window = act.window
            // true = 内容避开系统栏（会在系统栏位置留出白条）；false = 内容铺满整屏
            WindowCompat.setDecorFitsSystemWindows(window, !immersive)
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
                window.isStatusBarContrastEnforced = false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val lp = window.attributes
                lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                window.attributes = lp
            }
            val insets = WindowCompat.getInsetsController(window, window.decorView)
            if (immersive) {
                insets.hide(WindowInsetsCompat.Type.systemBars())
                insets.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                insets.show(WindowInsetsCompat.Type.systemBars())
            }
            onDispose {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val w = act.window
                WindowCompat.setDecorFitsSystemWindows(w, true)
                WindowCompat.getInsetsController(w, w.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // 播放时保持屏幕常亮
    DisposableEffect(activity) {
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    // 退到后台自动暂停
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) controllerRef.value?.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun backToPortrait() {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    }

    // 全屏 / 横屏时返回键先退出全屏，而不是直接退出播放页
    BackHandler(enabled = immersive) {
        if (fullscreen) {
            fullscreen = false
            if (isLandscape) backToPortrait()
        } else {
            backToPortrait()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (immersive) Color.Black else MaterialTheme.colorScheme.background),
    ) {
        when {
            vm.loading -> LoadingBox()
            vm.error != null -> ErrorBox(
                message = vm.error!!,
                onRetry = { vm.load(vm.groupIndex, vm.episodeIndex) },
            )

            d == null -> ErrorBox(message = "没有可播放的内容", onRetry = null)
            else -> {
                // 竖屏时按视频原始比例定高度（不拉伸）；全屏/横屏时铺满整屏，由 TextureView 做等比缩放留黑边
                val ratio = if (snap.videoWidth > 0 && snap.videoHeight > 0) {
                    (snap.videoWidth.toFloat() / snap.videoHeight.toFloat()).coerceIn(0.6f, 2.4f)
                } else {
                    16f / 9f
                }
                Box(
                    modifier = if (immersive) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(ratio)
                    }.background(Color.Black),
                ) {
                    PlayerSurface(
                        controller = controller,
                        videoWidth = snap.videoWidth,
                        videoHeight = snap.videoHeight,
                        modifier = Modifier.fillMaxSize(),
                    )

                    val hasPicture = firstFrame || (prepared && snap.positionMs > 1_500L)
                    if (!hasPicture && playError == null) BufferingIndicator()

                    if (playError != null) {
                        Surface(
                            color = Color(0xCC1B1B1B),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.align(Alignment.Center).padding(20.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(16.dp),
                            ) {
                                Text(
                                    text = playError ?: "",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    text = "点击重试",
                                    color = AppTokens.Accent,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier
                                        .padding(top = 10.dp)
                                        .clickable {
                                            playError = null
                                            retryKey++
                                        },
                                )
                            }
                        }
                    } else {
                        PlayerGestureLayer(
                            controller = controller,
                            onSeek = { controller?.seekTo(it) },
                            onToggleControls = { controlsVisible = !controlsVisible },
                        )
                        if (controlsVisible) {
                            PlayerControlOverlay(
                                title = d.name,
                                episodeName = episodeName,
                                fullscreen = immersive,
                                playing = snap.playing,
                                positionMs = snap.positionMs,
                                durationMs = snap.durationMs,
                                bufferedMs = snap.bufferedMs,
                                speed = speed,
                                onBack = {
                                    if (!immersive) {
                                        onBack()
                                    } else if (fullscreen) {
                                        fullscreen = false
                                        if (isLandscape) backToPortrait()
                                    } else {
                                        // 只是把手机横过来了：返回即转回竖屏
                                        backToPortrait()
                                    }
                                },
                                onTogglePlay = {
                                    if (snap.playing) controller?.pause() else controller?.play()
                                },
                                onSeek = { controller?.seekTo(it) },
                                onSpeed = {
                                    speed = it
                                    controller?.setSpeed(it)
                                },
                                onToggleFullscreen = { fullscreen = !fullscreen },
                            )
                            if (!snap.playing && prepared) {
                                CenterPlayButton(playing = false) { controller?.play() }
                            }
                        }
                        if (showResumeHint) {
                            Surface(
                                color = Color(0xCC16A34A),
                                shape = RoundedCornerShape(AppTokens.RadiusPill),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(12.dp),
                            ) {
                                Text(
                                    text = "已从上次 ${formatMs(startMs)} 继续播放",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }

                if (!immersive) {
                    EpisodePanel(
                        d = d,
                        vm = vm,
                        engineLabel = engine.label +
                            if (engine == PlayerEngine.EXO && fallbackDone) "（已回退）" else "",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

private fun createController(ctx: Context, engine: PlayerEngine): PlaybackController? =
    when (engine) {
        PlayerEngine.IJK -> if (IjkPlayerController.loadLibraries()) IjkPlayerController(ctx) else null
        PlayerEngine.EXO -> ExoPlayerController(ctx)
    }

/** 标题 + 线路 + 选集（全屏时隐藏） */
@Composable
private fun EpisodePanel(
    d: VodDetail,
    vm: PlayerViewModel,
    engineLabel: String,
    modifier: Modifier = Modifier,
) {
    val dark = LocalAppDark.current
    val cardSurface = if (dark) AppTokens.GlassDark else AppTokens.GlassLight
    val hairline = if (dark) AppTokens.HairlineDark else AppTokens.HairlineLight
    LazyColumn(modifier = modifier.fillMaxSize()) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(width = 4.dp, height = 18.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(AppTokens.Accent),
                )
                Text(
                    text = "${d.name} · ${vm.currentEpisodeName() ?: ""}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    color = cardSurface,
                    shape = RoundedCornerShape(AppTokens.RadiusPill),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = AppTokens.AccentDark,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = engineLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        item {
            Text(
                text = "播放线路",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 2.dp),
            )
        }
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                items(d.groups.size) { i ->
                    val selected = i == vm.groupIndex
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { vm.switchEpisode(i, 0) },
                    ) {
                        Text(
                            text = d.groups[i].from,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold
                            else androidx.compose.ui.text.font.FontWeight.Normal,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                        )
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .size(width = 40.dp, height = 2.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(AppTokens.Accent),
                            )
                        }
                    }
                }
            }
        }
        val group = d.groups.getOrNull(vm.groupIndex)
        if (group != null) {
            item {
                Text(
                    text = "选集 · 共 ${group.episodes.size} 集",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 6.dp),
                )
            }
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                ) {
                    group.episodes.forEachIndexed { index, ep ->
                        val selected = index == vm.episodeIndex
                        val bg = if (selected) AppTokens.AccentDark
                        else if (dark) AppTokens.GlassDark else AppTokens.GlassLight
                        val fg = if (selected) Color.White
                        else MaterialTheme.colorScheme.onSurface
                        val stroke = if (selected) AppTokens.AccentDark else hairline
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(AppTokens.RadiusSm))
                                .border(1.dp, stroke, RoundedCornerShape(AppTokens.RadiusSm))
                                .background(bg)
                                .clickable { vm.switchEpisode(vm.groupIndex, index) }
                                .padding(horizontal = 12.dp),
                        ) {
                            Text(
                                text = ep.name.ifBlank { "第${index + 1}集" },
                                color = fg,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.SemiBold
                                else androidx.compose.ui.text.font.FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.padding(bottom = 24.dp)) }
    }
}
