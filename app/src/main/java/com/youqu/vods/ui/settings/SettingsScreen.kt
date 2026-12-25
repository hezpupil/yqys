package com.youqu.vods.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.PageTopBar
import com.youqu.vods.ui.player.PlayerEngine
import com.youqu.vods.ui.theme.AppTokens
import com.youqu.vods.ui.theme.LocalAppDark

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

    LaunchedEffect(sources) {
        container.sourceHealth.checkAll(sources)
    }

    var showAbout by remember { mutableStateOf(false) }
    var showTheme by remember { mutableStateOf(false) }

    val enabled = sources.filter { it.enabled }
    val availableCount = enabled.count { status[it.id] != false }
    val dark = LocalAppDark.current
    val cardSurface = if (dark) AppTokens.GlassDark else AppTokens.GlassLight
    val hairline = if (dark) AppTokens.HairlineDark else AppTokens.HairlineLight

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(title = "设置")

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 当前数据源摘要卡
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(AppTokens.RadiusLg),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.Dns,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "当前数据源",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = current?.name ?: "未选择",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                            )
                        }
                        Text(
                            text = "可用 $availableCount",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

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
                val themeMode by container.settings.themeMode.collectAsStateWithLifecycle()
                val themeLabel = when (themeMode) {
                    1 -> "浅色"
                    2 -> "深色"
                    else -> "跟随系统"
                }
                Entry(
                    icon = Icons.Filled.Settings,
                    title = "主题外观",
                    subtitle = themeLabel,
                    onClick = { showTheme = true },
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
                    text = "友趣影视 v1.9.0 · 通用影视聚合客户端\n本应用不提供任何影视内容，全部数据来自你配置的数据源",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                )
            }
        }
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) {
                    Text("知道了", color = MaterialTheme.colorScheme.primary)
                }
            },
            title = { Text("关于 友趣影视", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "版本 1.9.0\n\n" +
                        "本应用是一个通用影视聚合客户端，" +
                        "本身不提供任何内容，所有影视数据均来自远程下发的第三方资源站接口。\n\n" +
                        "请自行确认所接入内容源的合法授权。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
        )
    }

    if (showTheme) {
        val themeMode by container.settings.themeMode.collectAsStateWithLifecycle()
        AlertDialog(
            onDismissRequest = { showTheme = false },
            confirmButton = {
                TextButton(onClick = { showTheme = false }) {
                    Text("取消")
                }
            },
            title = { Text("主题外观", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    ThemeOption("跟随系统", themeMode == 0) {
                        container.settings.setThemeMode(0)
                        showTheme = false
                    }
                    ThemeOption("浅色", themeMode == 1) {
                        container.settings.setThemeMode(1)
                        showTheme = false
                    }
                    ThemeOption("深色", themeMode == 2) {
                        container.settings.setThemeMode(2)
                        showTheme = false
                    }
                }
            },
        )
    }
}

@Composable
private fun ThemeOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
        }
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
    val dark = LocalAppDark.current
    val cardSurface = if (dark) AppTokens.GlassDark else AppTokens.GlassLight
    val hairline = if (dark) AppTokens.HairlineDark else AppTokens.HairlineLight
    Surface(
        color = cardSurface,
        shape = RoundedCornerShape(AppTokens.RadiusLg),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, hairline, RoundedCornerShape(AppTokens.RadiusLg))
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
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
                    shape = RoundedCornerShape(AppTokens.RadiusPill),
                ) {
                    Text(
                        text = "NEW",
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}
