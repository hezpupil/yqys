package com.youqu.vods.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.youqu.vods.data.model.VodSource
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.EmptyBox
import com.youqu.vods.ui.components.PageTopBar
import com.youqu.vods.ui.components.StateBox
import com.youqu.vods.ui.theme.AppTokens
import com.youqu.vods.ui.theme.LocalAppDark
import kotlinx.coroutines.launch

/**
 * 二级「选择数据源」页面
 * - 测速结果缓存复用，重复进入不会重新测速；仅网络变化或手动刷新时重测
 * - 显示每个站点的响应耗时（ms），请求不通的站点自动隐藏
 * - 点击即切换为当前数据源并返回设置页
 */
@Composable
fun SourceSelectScreen(onBack: () -> Unit) {
    val container = AppGraph.container
    val sources by container.sourceStore.sources.collectAsStateWithLifecycle()
    val currentId by container.sourceStore.currentId.collectAsStateWithLifecycle()
    val status by container.sourceHealth.status.collectAsStateWithLifecycle()
    val results by container.sourceHealth.results.collectAsStateWithLifecycle()
    val checking by container.sourceHealth.checking.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    LaunchedEffect(sources) {
        container.sourceHealth.checkAll(sources)
    }

    val enabled = sources.filter { it.enabled }
    val available = enabled.filter { status[it.id] != false }
    val hiddenCount = enabled.count { status[it.id] == false }
    val dark = LocalAppDark.current
    val cardSurface = if (dark) AppTokens.GlassDark else AppTokens.GlassLight
    val hairline = if (dark) AppTokens.HairlineDark else AppTokens.HairlineLight

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = "选择数据源",
            actions = {
                IconButton(
                    onClick = {
                        scope.launch { container.sourceHealth.checkAll(sources, force = true) }
                    },
                    enabled = !checking,
                ) {
                    if (checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = AppTokens.AccentDark,
                        )
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "重新检测")
                    }
                }
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            },
        )

        if (checking) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = AppTokens.AccentDark,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(
                text = if (checking) "正在测速…" else "可用 ${available.size} 个站点 · 网络变化时自动测速",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }

        when {
            checking && available.isEmpty() -> StateBox(
                icon = {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp),
                    )
                },
                title = "正在检测数据源",
                description = "请稍候，正在逐个探测站点可用性",
            )

            !checking && available.isEmpty() -> EmptyBox(
                text = "暂无可用数据源\n可稍后点右上角重新检测",
            )

            else -> LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(available, key = { it.id }) { s ->
                    SourceOptionRow(
                        source = s,
                        selected = s.id == currentId,
                        latencyMs = results[s.id]?.latencyMs,
                        onClick = {
                            container.sourceStore.setCurrent(s.id)
                            onBack()
                        },
                    )
                }
                if (hiddenCount > 0) {
                    item {
                        Surface(
                            color = cardSurface,
                            shape = RoundedCornerShape(AppTokens.RadiusMd),
                            border = androidx.compose.foundation.BorderStroke(1.dp, hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "已隐藏 $hiddenCount 个超时或不可用的站点（网络变化或点右上角刷新时重新测速）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceOptionRow(
    source: VodSource,
    selected: Boolean,
    latencyMs: Long?,
    onClick: () -> Unit,
) {
    val dark = LocalAppDark.current
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer
    else if (dark) AppTokens.GlassDark else AppTokens.GlassLight
    val stroke = if (selected) MaterialTheme.colorScheme.primary
    else if (dark) AppTokens.HairlineDark else AppTokens.HairlineLight
    Surface(
        color = bg,
        shape = RoundedCornerShape(AppTokens.RadiusLg),
        border = androidx.compose.foundation.BorderStroke(1.dp, stroke),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = source.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Surface(
                    color = if (selected) MaterialTheme.colorScheme.surface
                    else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = if (source.remote) "远程下发" else "本地配置",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Text(
                    text = source.api,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                color = if (selected) MaterialTheme.colorScheme.surface
                else MaterialTheme.colorScheme.primaryContainer,
                shape = AppTokens.PillShape,
            ) {
                Text(
                    text = latencyMs?.let { "${it} ms" } ?: "…",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            if (selected) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = "当前使用",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
