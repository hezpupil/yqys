package com.youqu.vods.ui.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.youqu.vods.data.model.VodDetail
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.ErrorBox
import com.youqu.vods.ui.components.LoadingBox
import com.youqu.vods.ui.components.PageTopBar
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
    val d = vm.detail
    var playerError by remember { mutableStateOf<String?>(null) }
    var fullscreen by remember { mutableStateOf(false) }
    val url = vm.currentUrl()
    val episodeName = vm.currentEpisodeName()

    // 播放器实例放在本层：切换全屏时不会重建，播放不中断
    val player = remember {
        val ds = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(25_000)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 2_000, 5_000)
            .build()
        ExoPlayer.Builder(ctx)
            .setMediaSourceFactory(DefaultMediaSourceFactory(ds))
            .setLoadControl(loadControl)
            .build()
    }

    // 准备当前集
    LaunchedEffect(url) {
        if (url.isNullOrBlank()) return@LaunchedEffect
        playerError = null
        val mime = if (url.lowercase().substringBefore("?").endsWith(".mp4")) {
            MimeTypes.VIDEO_MP4
        } else {
            MimeTypes.APPLICATION_M3U8 // m3u8 地址常无后缀，必须显式声明，否则黑屏
        }
        val item = MediaItem.Builder()
            .setUri(url)
            .setMimeType(mime)
            .build()
        player.setMediaItem(item, vm.resumePositionMs)
        player.prepare()
        player.playWhenReady = true
    }

    // 播放错误回调 + 播完自动下一集
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(err: PlaybackException) {
                playerError = err.errorCodeName + "：" + (err.message ?: "播放失败")
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    val next = vm.nextEpisodeOrNull()
                    if (next != null) vm.switchEpisode(next.first, next.second)
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // 每 5 秒保存进度；离开页面时保存一次
    LaunchedEffect(player) {
        while (true) {
            delay(5_000)
            if (player.isPlaying) {
                vm.saveProgress(player.currentPosition, player.duration)
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (player.isPlaying) vm.saveProgress(player.currentPosition, player.duration)
                    player.pause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            vm.saveProgress(player.currentPosition, player.duration)
            player.release()
        }
    }

    // 全屏：横屏 + 隐藏系统栏（沉浸式）；退出时恢复
    DisposableEffect(fullscreen, activity) {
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
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (fullscreen) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
            onDispose {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val w = act.window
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

    // 全屏状态下返回键先退出全屏，而不是直接退出播放页
    BackHandler(enabled = fullscreen) { fullscreen = false }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (fullscreen) Color.Black else MaterialTheme.colorScheme.background),
    ) {
        if (!fullscreen) {
            PageTopBar(
                title = d?.name ?: "播放",
                actions = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        }

        when {
            vm.loading -> LoadingBox()
            vm.error != null -> ErrorBox(
                message = vm.error!!,
                onRetry = { vm.load(vm.groupIndex, vm.episodeIndex) },
            )

            d == null -> ErrorBox(message = "没有可播放的内容", onRetry = null)
            else -> {
                VideoStage(
                    player = player,
                    fullscreen = fullscreen,
                    title = d.name,
                    episodeName = episodeName,
                    error = playerError,
                    onToggleFullscreen = { fullscreen = !fullscreen },
                    onExitFullscreen = { fullscreen = false },
                    onRetry = {
                        playerError = null
                        player.prepare()
                        player.playWhenReady = true
                    },
                )
                if (!fullscreen) {
                    EpisodePanel(d = d, vm = vm, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** 播放器区域：普通模式 16:9，全屏模式铺满屏幕；右上角全屏按钮 */
@Composable
private fun VideoStage(
    player: ExoPlayer,
    fullscreen: Boolean,
    title: String,
    episodeName: String?,
    error: String?,
    onToggleFullscreen: () -> Unit,
    onExitFullscreen: () -> Unit,
    onRetry: () -> Unit,
) {
    Box(
        modifier = (if (fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .background(Color.Black)
            .then(if (fullscreen) Modifier else Modifier.aspectRatio(16f / 9f)),
    ) {
        AndroidView(
            factory = { pctx ->
                PlayerView(pctx).apply { useController = true }
            },
            update = { view -> view.player = player },
            modifier = Modifier.fillMaxSize(),
        )

        // 左上角：全屏时显示返回（退出全屏）+ 当前集
        if (fullscreen) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OverlayButton(onClick = onExitFullscreen) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "退出全屏",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = "$title · ${episodeName ?: ""}",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }

        // 右上角：全屏切换
        OverlayButton(
            onClick = onToggleFullscreen,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
        ) {
            Icon(
                imageVector = if (fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                contentDescription = if (fullscreen) "退出全屏" else "全屏",
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }

        if (error != null) {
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
                        text = error,
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "点击重试",
                        color = Color(0xFF7AA2FF),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .clickable(onClick = onRetry),
                    )
                }
            }
        }
    }
}

/** 播放器上的半透明圆形按钮 */
@Composable
private fun OverlayButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        color = Color(0x66000000),
        shape = CircleShape,
        modifier = modifier
            .size(36.dp)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

/** 标题 + 线路 + 选集（全屏时隐藏） */
@Composable
private fun EpisodePanel(
    d: VodDetail,
    vm: PlayerViewModel,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier = modifier.fillMaxSize()) {
        item {
            Text(
                text = "${d.name} · ${vm.currentEpisodeName() ?: ""}",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
        item {
            Text(
                text = "线路 / 选集",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                items(d.groups.size) { i ->
                    val selected = i == vm.groupIndex
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.clickable { vm.switchEpisode(i, 0) },
                    ) {
                        Text(
                            text = d.groups[i].from,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }
        val group = d.groups.getOrNull(vm.groupIndex)
        if (group != null) {
            // 选集用自适应换行的 FlowRow：集数名称完整显示，不再被等宽格子截断
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    group.episodes.forEachIndexed { index, ep ->
                        val selected = index == vm.episodeIndex
                        Surface(
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.clickable { vm.switchEpisode(vm.groupIndex, index) },
                        ) {
                            Text(
                                text = ep.name.ifBlank { "第${index + 1}集" },
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.padding(bottom = 24.dp)) }
    }
}
