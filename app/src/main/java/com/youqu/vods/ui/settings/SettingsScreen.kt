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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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

/** 设置页：数据源查看/切换 / 收藏 / 历史 / 在线更新 / 关于 */
@Composable
fun SettingsScreen(
    onOpenFavorites: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenUpdate: () -> Unit,
) {
    val container = AppGraph.container
    val sources by container.sourceStore.sources.collectAsStateWithLifecycle()
    val currentId by container.sourceStore.currentId.collectAsStateWithLifecycle()
    val status by container.sourceHealth.status.collectAsStateWithLifecycle()
    val checking by container.sourceHealth.checking.collectAsStateWithLifecycle()
    val current = sources.find { it.id == currentId } ?: sources.firstOrNull { it.enabled }

    // 进入设置页自动探测数据源可用性（结果仅本次打开有效，不可用的不显示）
    LaunchedEffect(sources) {
        container.sourceHealth.checkAll(sources)
    }

    var showAbout by remember { mutableStateOf(false) }

    // 可用源 = 启用 且 未被探测判定为不可用（未探测过的默认显示）
    val available = sources.filter { it.enabled && status[it.id] != false }
    val hiddenCount = sources.count { it.enabled && status[it.id] == false }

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
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // —— 数据源查看 / 更换 ——
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Text(
                        "数据源（可用 ${available.size} 个）",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (checking) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "检测中",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            items(available.size) { i ->
                val s = available[i]
                SourceRow(
                    name = s.name,
                    remarks = if (s.remote) "远程下发" else "本地",
                    selected = s.id == current?.id,
                    onClick = { container.sourceStore.setCurrent(s.id) },
                )
            }
            if (hiddenCount > 0) {
                item {
                    Text(
                        "已隐藏 $hiddenCount 个不可用的数据源",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
            if (!checking && available.isEmpty()) {
                item {
                    Text(
                        "暂无可用数据源，请稍后重试或联系服务端更新 sources.json",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                }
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
                Entry(
                    icon = Icons.Default.SystemUpdate,
                    title = "检查更新",
                    subtitle = "检查并安装新版本",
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
                    text = "友趣影视 v1.2.0 · 通用 MacCMS 客户端\n本应用不提供任何影视内容，全部数据来自你配置的数据源",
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
                    "版本 1.2.0\n\n" +
                        "本应用是一个通用 MacCMS(苹果CMS) V10 JSON 接口客户端，" +
                        "本身不提供任何内容，所有影视数据均来自远程下发的第三方数据源接口。\n\n" +
                        "接口格式：{地址}/api.php/provide/vod/?ac=list|detail\n" +
                        "请自行确认所接入内容源的合法授权。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
        )
    }
}

@Composable
private fun SourceRow(
    name: String,
    remarks: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (remarks.isNotBlank()) {
                    Text(
                        remarks,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (selected) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = "当前使用",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun Entry(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit) {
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
