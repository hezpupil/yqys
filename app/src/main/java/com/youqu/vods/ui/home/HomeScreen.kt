package com.youqu.vods.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.ErrorBox
import com.youqu.vods.ui.components.LoadingBox
import com.youqu.vods.ui.components.PageTopBar
import com.youqu.vods.ui.components.VodCard

@Composable
fun HomeScreen(
    onOpenSearch: () -> Unit,
    onOpenDetail: (sourceId: String, vodId: String) -> Unit,
    onOpenSettings: () -> Unit,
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

    // 远程源同步完成 / 设置里换了源 → 重新加载；首页始终展示可正常请求的数据源内容
    LaunchedEffect(currentId, sources) {
        vm.ensure(currentId)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = "友趣影视",
            actions = {
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Default.Search, contentDescription = "搜索")
                }
            },
        )

        when {
            vm.loading -> LoadingBox()
            vm.error != null -> ErrorBox(message = vm.error!!, onRetry = { vm.refresh() })
            vm.currentSource == null -> EmptySources(onOpenSettings)
            vm.items.isEmpty() -> LoadingBox(text = "该数据源暂无内容")
            else -> HomeGrid(vm = vm, onOpenDetail = onOpenDetail)
        }
    }
}

@Composable
private fun HomeGrid(vm: HomeViewModel, onOpenDetail: (String, String) -> Unit) {
    val gridState = rememberLazyGridState()

    val shouldLoadMore by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= info.totalItemsCount - 6
        }
    }
    LaunchedEffect(shouldLoadMore, vm.page, vm.pageCount) {
        if (shouldLoadMore && vm.page < vm.pageCount) vm.loadMore()
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 105.dp),
        state = gridState,
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            CategoryChips(vm)
        }
        items(vm.items, key = { "${it.sourceId}:${it.vodId}" }) { item ->
            VodCard(
                name = item.name,
                pic = item.pic,
                remarks = item.remarks,
                onClick = { onOpenDetail(item.sourceId, item.vodId) },
            )
        }
        if (vm.loadingMore) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                    Text("加载中…", style = MaterialTheme.typography.bodySmall)
                }
            }
        } else if (vm.page >= vm.pageCount && vm.items.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                    Text("没有更多了", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun CategoryChips(vm: HomeViewModel) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
    ) {
        item {
            CategoryChip(
                label = "全部",
                selected = vm.selectedCategory == null,
                onClick = { vm.selectCategory(null) },
            )
        }
        items(vm.categories.size) { i ->
            val c = vm.categories[i]
            CategoryChip(
                label = c.typeName,
                selected = vm.selectedCategory == c.typeId,
                onClick = { vm.selectCategory(c.typeId) },
            )
        }
    }
}

@Composable
fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        color = bg,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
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
