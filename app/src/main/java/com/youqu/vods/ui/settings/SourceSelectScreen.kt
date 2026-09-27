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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.youqu.vods.data.model.VodSource
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.EmptyBox
import com.youqu.vods.ui.components.PageTopBar
import kotlinx.coroutines.launch

/**
 * 二级「选择数据源」页面：设置页入口进入，不直接在设置页平铺全部站点。
 * - 进入即自动探测各源可用性（仅本次打开有效）
 * - 请求不通的站点自动隐藏
 * - 点击即切换为当前数据源并返回设置页
 */
@Composable
fun SourceSelectScreen(onBack: () -> Unit) {
    val container = AppGraph.container
    val sources by container.sourceStore.sources.collectAsStateWithLifecycle()
    val currentId by container.sourceStore.currentId.collectAsStateWithLifecycle()
    val status by container.sourceHealth.status.collectAsStateWithLifecycle()
    val checking by container.sourceHealth.checking.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    LaunchedEffect(sources) {
        container.sourceHealth.checkAll(sources)
    }

    val enabled = sources.filter { it.enabled }
    val available = enabled.filter { status[it.id] != false }
    val hiddenCount = enabled.count { status[it.id] == false }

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
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "重新检测")
                    }
                }
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            },
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
        ) {
            Text(
                text = if (checking) "正在检测可用性…" else "可用 ${available.size} 个站点",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }

        if (!checking && available.isEmpty()) {
            EmptyBox(text = "暂无可用数据源\n可稍后点右上角重新检测")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(available, key = { it.id }) { s ->
                    SourceOptionRow(
                        source = s,
                        selected = s.id == currentId,
                        onClick = {
                            container.sourceStore.setCurrent(s.id)
                            onBack()
                        },
                    )
                }
                if (hiddenCount > 0) {
                    item {
                        Text(
                            text = "已隐藏 $hiddenCount 个请求失败的站点（仅本次打开有效，可点右上角重新检测）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        )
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
                    text = source.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (source.remote) "远程下发 · ${source.api}" else "本地 · ${source.api}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (selected) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = "当前使用",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
