package com.youqu.vods.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.EmptyBox
import com.youqu.vods.ui.components.ErrorBox
import com.youqu.vods.ui.components.LoadingBox
import com.youqu.vods.ui.components.PageTopBar
import com.youqu.vods.ui.components.VodCard

@Composable
fun HomeScreen(
    onOpenSearch: () -> Unit,
    onOpenDetail: (sourceId: String, vodId: String) -> Unit,
    onOpenCategory: (typeId: String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUpdate: () -> Unit,
    vm: HomeViewModel = viewModel(factory = viewModelFactory {
        initializer {
            HomeViewModel(
                AppGraph.container.repo,
                AppGraph.container.sourceStore,
                AppGraph.container.sourceHealth,
            )
        }
    }),
) {
    val sources by AppGraph.container.sourceStore.sources.collectAsStateWithLifecycle()
    val currentId by AppGraph.container.sourceStore.currentId.collectAsStateWithLifecycle()
    // 启动时静默检查到的新版本（> 当前版本才提示）
    val pendingUpdate by AppGraph.container.settings.pendingUpdate.collectAsStateWithLifecycle()
    val hasUpdate = pendingUpdate > AppGraph.container.updater.currentVersionCode()

    // 远程源同步完成 / 设置里换了源 → 重新加载；首页始终展示可正常请求的数据源内容
    LaunchedEffect(currentId, sources) {
        vm.ensure(currentId)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = "友趣影视",
            actions = {
                if (hasUpdate) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .clickable(onClick = onOpenUpdate),
                    ) {
                        Text(
                            text = "有新版本",
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Default.Search, contentDescription = "搜索")
                }
            },
        )

        when {
            vm.loading -> LoadingBox()
            vm.error != null -> ErrorBox(message = vm.error!!, onRetry = { vm.refresh() })
            vm.currentSource == null -> EmptySources(onOpenSettings)
            vm.sections.isEmpty() -> EmptyBox(text = "该站点暂无内容")
            else -> SectionList(
                sections = vm.sections,
                onOpenDetail = onOpenDetail,
                onOpenCategory = onOpenCategory,
            )
        }
    }
}

/** 电影 / 电视剧 / 综艺 / 动漫 四个分区，每区最新 6 条（不足会自动补齐） */
@Composable
private fun SectionList(
    sections: List<HomeSection>,
    onOpenDetail: (String, String) -> Unit,
    onOpenCategory: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        sections.forEach { sec ->
            item(key = "head_${sec.title}") {
                SectionHeader(sec = sec, onOpenCategory = onOpenCategory)
            }
            val rows = sec.items.chunked(3)
            items(rows.size, key = { "row_${sec.title}_$it" }) { ri ->
                Row(modifier = Modifier.padding(horizontal = 6.dp)) {
                    rows[ri].forEach { item ->
                        VodCard(
                            name = item.name,
                            pic = item.pic,
                            remarks = item.remarks,
                            onClick = { onOpenDetail(item.sourceId, item.vodId) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(3 - rows[ri].size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(sec: HomeSection, onOpenCategory: (String) -> Unit) {
    val tid = sec.typeId
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = sec.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (tid != null) {
            Text(
                text = "更多 ›",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clickable { onOpenCategory(tid) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun EmptySources(onOpenSettings: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "还没有可用数据源\n\n请到「设置 → 数据源」里\n选择一个能正常访问的站点",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .padding(top = 20.dp)
                .clickable(onClick = onOpenSettings),
        ) {
            Text(
                text = "去设置",
                color = MaterialTheme.colorScheme.onPrimary,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
            )
        }
    }
}
