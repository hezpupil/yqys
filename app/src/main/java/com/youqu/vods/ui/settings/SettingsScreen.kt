package com.youqu.vods.ui.settings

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.player.PlayerEngine

/** 设置页：数据源（二级页面选择）/ 收藏 / 历史 / 在线更新 / 关于 */
@Composable
fun SettingsScreen(
    onOpenSourceSelect: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenUpdate: () -> Unit,
) {
    val container = AppGraph.container
    val sources by container.sourceStore.sources.collectAsStateWithLifecycle()
    val currentId by container.sourceStore.currentId.collectAsStateWithLifecycle()
    val status by container.sourceHealth.status.collectAsStateWithLifecycle()
    val current = sources.find { it.id == currentId } ?: sources.firstOrNull { it.enabled }

    // 进入设置页自动探测一次数据源可用性（结果仅本次打开有效）
    LaunchedEffect(sources) {
        container.sourceHealth.checkAll(sources)
    }

    var showAbout by remember { mutableStateOf(false) }

    val enabled = sources.filter { it.enabled }
    val availableCount = enabled.count { status[it.id] != false }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 40.dp, bottom = 8.dp, start = 20.dp, end = 20.dp),
        ) {
            Text("设置", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "当前数据源：${current?.name ?: "未选择"}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // —— 数据源：二级页面选择，不在设置页直接铺开全部站点 ——
            item {
                Entry(
                    icon = Icons.Default.Dns,
                    title = "数据源",
                    subtitle = if (availableCount > 0) {
                        "可用 $availableCount 个 · 点击切换"
                    } else {
                        "暂无可用站点 · 点击检测并切换"
                    },
                    onClick = onOpenSourceSelect,
                )
            }
            item {
                Entry(
                    icon = Icons.Default.Favorite,
                    title = "我的收藏",
                    subtitle = null,
                    onClick = onOpenFavorites,
                )
            }
            item {
                Entry(
                    icon = Icons.Default.History,
                    title = "观看历史",
                    subtitle = null,
                    onClick = onOpenHistory,
                )
            }
            item {
                val engineCode by container.settings.playerEngine.collectAsStateWithLifecycle()
                val engine = PlayerEngine.of(engineCode)
                Entry(
                    icon = Icons.Default.PlayArrow,
                    title = "播放内核",
                    subtitle = "当前 ${engine.label} · 点击切换为 ${PlayerEngine.other(engine).label}",
                    onClick = { container.settings.setPlayerEngine(PlayerEngine.other(engine).code) },
                )
            }
            item {
                val pendingUpdate by container.settings.pendingUpdate.collectAsStateWithLifecycle()
                val hasUpdate = pendingUpdate > container.updater.currentVersionCode()
                Entry(
                    icon = Icons.Default.SystemUpdate,
                    title = "检查更新",
                    subtitle = if (hasUpdate) "有新版本可用 · 点击更新" else "检查并安装新版本",
                    badge = hasUpdate,
                    onClick = onOpenUpdate,
                )
            }
            item {
                Entry(
                    icon = Icons.Default.Info,
                    title = "关于",
                    subtitle = null,
                    onClick = { showAbout = true },
                )
            }
            item {
                Text(
                    text = "友趣影视 v1.8.0 · 通用影视聚合客户端\n本应用不提供任何影视内容，全部数据来自你配置的数据源",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                )
            }
        }
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) { Text("知道了") }
            },
            title = { Text("关于 友趣影视") },
            text = {
                Text(
                    "版本 1.8.0\n\n" +
                        "本应用是一个通用影视聚合客户端，" +
                        "本身不提供任何内容，所有影视数据均来自远程下发的第三方资源站接口。\n\n" +
                        "请自行确认所接入内容源的合法授权。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
        )
    }
}

@Composable
private fun Entry(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    badge: Boolean = false,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (badge) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (badge) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        text = "NEW",
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
