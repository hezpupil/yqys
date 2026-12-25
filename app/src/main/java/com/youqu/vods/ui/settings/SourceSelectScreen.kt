package com.youqu.vods.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.EmptyBox
import com.youqu.vods.ui.components.PageTopBar
import com.youqu.vods.ui.components.SourcePickerCaption
import com.youqu.vods.ui.components.SourcePickerList
import com.youqu.vods.ui.components.StateBox
import com.youqu.vods.ui.theme.AppTokens
import kotlinx.coroutines.launch

/**
 * 二级「选择数据源」页面
 * - 测速结果缓存复用，重复进入不会重新测速；仅网络变化或手动刷新时重测
 * - 按测速耗时升序排列，失败源不隐藏、排在末尾
 * - 点击即切换为当前数据源并返回设置页
 */
@Composable
fun SourceSelectScreen(onBack: () -> Unit) {
    val container = AppGraph.container
    val sources by container.sourceStore.sources.collectAsStateWithLifecycle()
    val currentId by container.sourceStore.currentId.collectAsStateWithLifecycle()
    val results by container.sourceHealth.results.collectAsStateWithLifecycle()
    val checking by container.sourceHealth.checking.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    LaunchedEffect(sources) {
        container.sourceHealth.checkAll(sources)
    }

    val enabled = sources.filter { it.enabled }.ifEmpty { sources }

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
                        Icon(Icons.Default.Refresh, contentDescription = "重新测速")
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
            SourcePickerCaption(
                sources = enabled,
                results = results,
                checking = checking,
                modifier = Modifier.weight(1f),
            )
        }

        when {
            enabled.isEmpty() -> EmptyBox(text = "暂无数据源，请到设置里添加")
            checking && results.isEmpty() -> StateBox(
                icon = {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp),
                    )
                },
                title = "正在测速",
                description = "请稍候，正在逐个探测站点响应速度",
            )

            else -> SourcePickerList(
                sources = enabled,
                currentId = currentId,
                results = results,
                checking = checking,
                onSelect = { s ->
                    container.sourceHealth.markPicked(s.id)
                    container.sourceStore.setCurrent(s.id)
                    onBack()
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}
