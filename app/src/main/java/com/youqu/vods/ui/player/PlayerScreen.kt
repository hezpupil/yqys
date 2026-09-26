package com.youqu.vods.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = vm.detail?.name ?: "播放",
            actions = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            },
        )

        when {
            vm.loading -> LoadingBox()
            vm.error != null -> ErrorBox(message = vm.error!!, onRetry = { vm.load(vm.groupIndex, vm.episodeIndex) })
            else -> PlayerBody(vm = vm, onBack = onBack)
        }
    }
}

@Composable
private fun PlayerBody(vm: PlayerViewModel, onBack: () -> Unit) {
    val d = vm.detail ?: return
    val ctx = LocalContext.current
    var playerError by remember { mutableStateOf<String?>(null) }
    val url = vm.currentUrl()
    val episodeName = vm.currentEpisodeName()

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

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black),
            ) {
                AndroidView(
                    factory = { pctx ->
                        PlayerView(pctx).apply { useController = true }
                    },
                    update = { view -> view.player = player },
                    modifier = Modifier.fillMaxSize(),
                )
                if (playerError != null) {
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
                                text = playerError ?: "",
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = "点击重试",
                                color = Color(0xFF7AA2FF),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier
                                    .padding(top = 10.dp)
                                    .clickable {
                                        playerError = null
                                        player.prepare()
                                        player.playWhenReady = true
                                    },
                            )
                        }
                    }
                }
            }
        }
        item {
            Text(
                text = "${d.name} · ${episodeName ?: ""}",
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
            val rows = group.episodes.chunked(4)
            items(rows.size) { ri ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    rows[ri].forEachIndexed { ei, ep ->
                        val selected = ei == vm.episodeIndex
                        Surface(
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { vm.switchEpisode(vm.groupIndex, ei) },
                        ) {
                            Text(
                                text = ep.name,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            )
                        }
                    }
                    repeat(4 - rows[ri].size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        item { Spacer(Modifier.padding(bottom = 24.dp)) }
    }
}
