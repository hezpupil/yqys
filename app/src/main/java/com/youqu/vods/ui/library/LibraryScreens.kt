package com.youqu.vods.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.EmptyBox
import com.youqu.vods.ui.components.NetImage
import com.youqu.vods.ui.components.PageTopBar
import com.youqu.vods.util.Fmt

/** 收藏列表 */
@Composable
fun FavoritesScreen(onBack: () -> Unit, onOpenDetail: (String, String) -> Unit) {
    val favs by AppGraph.container.favoriteStore.items.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(title = "我的收藏", actions = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
        })
        if (favs.isEmpty()) {
            EmptyBox("还没有收藏，去详情页点 ♥ 吧")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(favs, key = { it.key }) { f ->
                    ListRow(
                        pic = f.pic,
                        title = f.name,
                        subtitle = f.remarks,
                        trailing = {
                            IconButton(onClick = {
                                AppGraph.container.favoriteStore.toggle(f.sourceId, f.vodId, f.name, f.pic, f.remarks)
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "删除", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                        onClick = { onOpenDetail(f.sourceId, f.vodId) },
                    )
                }
            }
        }
    }
}

/** 观看历史 */
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onOpenDetail: (String, String) -> Unit,
    /** 续播：直接进播放页，并带上历史里记录的线路/集数，从上次位置继续 */
    onResume: (sourceId: String, vodId: String, group: Int, episode: Int) -> Unit,
) {
    val history by AppGraph.container.historyStore.items.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(title = "观看历史", actions = {
            TextButton(onClick = { confirmClear = true }) { Text("清空") }
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
        })
        if (history.isEmpty()) {
            EmptyBox("暂无观看记录")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(history, key = { it.key }) { h ->
                    ListRow(
                        pic = h.pic,
                        title = h.name,
                        subtitle = "${h.episodeName} · 看到 ${Fmt.formatMs(h.positionMs)}" +
                            if (h.durationMs > 0) " / ${Fmt.formatMs(h.durationMs)}" else "",
                        trailing = {
                            IconButton(onClick = { AppGraph.container.historyStore.remove(h.key) }) {
                                Icon(Icons.Default.Delete, contentDescription = "删除", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                        onClick = { onResume(h.sourceId, h.vodId, h.groupIndex, h.episodeIndex) },
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空观看历史？") },
            confirmButton = {
                TextButton(onClick = {
                    AppGraph.container.historyStore.clear()
                    confirmClear = false
                }) { Text("清空") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ListRow(
    pic: String,
    title: String,
    subtitle: String?,
    trailing: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        NetImage(
            url = pic,
            desc = title,
            modifier = Modifier
                .size(64.dp, 88.dp)
                .clip(RoundedCornerShape(6.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
    }
}
