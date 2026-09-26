package com.youqu.vods.ui.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.ErrorBox
import com.youqu.vods.ui.components.LoadingBox
import com.youqu.vods.ui.components.NetImage
import com.youqu.vods.ui.components.PageTopBar
import com.youqu.vods.util.Fmt

@Composable
fun DetailScreen(
    sourceId: String,
    vodId: String,
    onBack: () -> Unit,
    onPlay: (groupIndex: Int, episodeIndex: Int) -> Unit,
    vm: DetailViewModel = viewModel(
        key = "detail_${sourceId}_$vodId",
        factory = viewModelFactory {
            initializer {
                DetailViewModel(
                    sourceId,
                    vodId,
                    AppGraph.container.repo,
                    AppGraph.container.favoriteStore,
                    AppGraph.container.historyStore,
                )
            }
        },
    ),
) {
    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = "详情",
            actions = {
                IconButton(onClick = {
                    vm.toggleFavorite()
                }) {
                    Icon(
                        imageVector = if (vm.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "收藏",
                        tint = if (vm.isFavorite) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            },
        )

        when {
            vm.loading -> LoadingBox()
            vm.error != null -> ErrorBox(message = vm.error!!, onRetry = { vm.load() })
            else -> DetailBody(vm = vm, onPlay = onPlay)
        }
    }
}

@Composable
private fun DetailBody(vm: DetailViewModel, onPlay: (Int, Int) -> Unit) {
    val d = vm.detail ?: return
    var groupIndex by remember { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row {
                NetImage(
                    url = d.pic,
                    desc = d.name,
                    modifier = Modifier
                        .width(120.dp)
                        .height(168.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        text = d.name,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    InfoLine("类型", d.typeName)
                    InfoLine("年份", d.year)
                    InfoLine("地区", d.area)
                    InfoLine("备注", d.remarks)
                    val history = vm.history()
                    if (history != null && history.positionMs > 0) {
                        Text(
                            text = "上次看到 ${history.episodeName} ${Fmt.formatMs(history.positionMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .clickable {
                                val gi = history?.groupIndex ?: 0
                                val ei = history?.episodeIndex ?: 0
                                vm.touchHistory(gi, ei)
                                onPlay(gi, ei)
                            },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                            Text(
                                text = if (history != null && history.positionMs > 0) "继续播放" else "立即播放",
                                color = MaterialTheme.colorScheme.onPrimary,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
        if (d.content.isNotBlank()) {
            item {
                Text(
                    text = if (expanded) d.content else d.content.take(120) + if (d.content.length > 120) "…" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable { expanded = !expanded },
                )
            }
        }
        item {
            Text("播放线路", style = MaterialTheme.typography.titleMedium)
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(d.groups.size) { i ->
                    val selected = i == groupIndex
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.clickable { groupIndex = i },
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
        val group = d.groups.getOrNull(groupIndex)
        if (group != null) {
            val rows = group.episodes.chunked(4)
            items(rows.size) { ri ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows[ri].forEachIndexed { ei, ep ->
                        OutlinedButton(
                            onClick = {
                                vm.touchHistory(groupIndex, ei)
                                onPlay(groupIndex, ei)
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = ep.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    // 补齐最后一行空位
                    repeat(4 - rows[ri].size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    if (value.isBlank()) return
    Text(
        text = "$label：$value",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
