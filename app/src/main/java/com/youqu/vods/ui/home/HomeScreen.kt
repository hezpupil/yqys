package com.youqu.vods.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
    onOpenMine: () -> Unit,
    onOpenDetail: (sourceId: String, vodId: String) -> Unit,
    onOpenSources: () -> Unit,
    vm: HomeViewModel = viewModel(factory = viewModelFactory {
        initializer {
            HomeViewModel(
                AppGraph.container.repo,
                AppGraph.container.sourceStore,
            )
        }
    }),
) {
    Column(modifier = Modifier.fillMaxSize()) {
        HomeTopBar(
            vm = vm,
            onOpenSearch = onOpenSearch,
            onOpenMine = onOpenMine,
        )

        when {
            vm.loading -> LoadingBox()
            vm.error != null -> ErrorBox(message = vm.error!!, onRetry = { vm.refresh() })
            vm.items.isEmpty() -> EmptySources(onOpenSources)
            else -> HomeGrid(vm = vm, onOpenDetail = onOpenDetail)
        }
    }
}

@Composable
private fun HomeTopBar(vm: HomeViewModel, onOpenSearch: () -> Unit, onOpenMine: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val enabledSources = vm.sources.filter { it.enabled }
    PageTopBar(
        title = "友趣影视",
        actions = {
            Box {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.clickable { menuOpen = true },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = vm.currentSource?.name ?: "选择数据源",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (enabledSources.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("暂无数据源，去添加") },
                            onClick = {
                                menuOpen = false
                                onOpenMine()
                            },
                        )
                    }
                    enabledSources.forEach { s ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = s.name + if (s.id == vm.currentSource?.id) " ✓" else "",
                                )
                            },
                            onClick = {
                                menuOpen = false
                                if (s.id != vm.currentSource?.id) {
                                    vm.selectSource(s.id)
                                }
                            },
                        )
                    }
                }
            }
            IconButton(onClick = onOpenSearch) {
                Icon(Icons.Default.Search, contentDescription = "搜索")
            }
            IconButton(onClick = onOpenMine) {
                Icon(Icons.Default.AccountCircle, contentDescription = "我的")
            }
        },
    )
}

@Composable
private fun HomeGrid(vm: HomeViewModel, onOpenDetail: (String, String) -> Unit) {
    val gridState = rememberLazyGridState()

    // 滚动接近底部时自动加载下一页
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
        contentPadding = PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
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
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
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
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun EmptySources(onOpenSources: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "还没有数据源\n\n请先到「我的 → 数据源管理」添加 MacCMS 接口地址\n例如：http://caiji.example.com/api.php/provide/vod",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .padding(top = 20.dp)
                .clickable(onClick = onOpenSources),
        ) {
            Text(
                text = "去添加数据源",
                color = MaterialTheme.colorScheme.onPrimary,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
            )
        }
    }
}
