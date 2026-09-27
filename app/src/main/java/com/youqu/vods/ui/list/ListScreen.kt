package com.youqu.vods.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.youqu.vods.ui.components.ErrorBox
import com.youqu.vods.ui.components.LoadingBox
import com.youqu.vods.ui.components.PageTopBar
import com.youqu.vods.ui.components.SourcePicker
import com.youqu.vods.ui.components.VodCard
import com.youqu.vods.ui.home.CategoryChip

/** 列表页：按分类浏览全站内容，支持上一页 / 下一页 */
@Composable
fun ListScreen(
    onOpenDetail: (sourceId: String, vodId: String) -> Unit,
    onOpenSettings: () -> Unit,
    vm: ListViewModel = viewModel(factory = viewModelFactory {
        initializer {
            ListViewModel(
                AppGraph.container.repo,
                AppGraph.container.sourceStore,
            )
        }
    }),
) {
    val sources by AppGraph.container.sourceStore.sources.collectAsStateWithLifecycle()

    LaunchedEffect(sources.size) {
        if (vm.currentSource == null) vm.refresh()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = "列表",
            actions = {
                SourcePicker(
                    sources = vm.sources,
                    current = vm.currentSource,
                    onSelect = { vm.selectSource(it) },
                    onManage = onOpenSettings,
                )
            },
        )

        when {
            vm.loading && vm.items.isEmpty() -> LoadingBox()
            vm.error != null -> ErrorBox(message = vm.error!!, onRetry = { vm.refresh() })
            vm.currentSource == null -> EmptyHint(onOpenSettings)
            else -> Column(modifier = Modifier.fillMaxSize()) {
                CategoryRow(vm)
                ListGrid(vm, onOpenDetail, modifier = Modifier.weight(1f))
                PagerBar(vm)
            }
        }
    }
}

@Composable
private fun CategoryRow(vm: ListViewModel) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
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
private fun ListGrid(
    vm: ListViewModel,
    onOpenDetail: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 105.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth(),
    ) {
        items(vm.items, key = { "${it.sourceId}:${it.vodId}:${vm.page}" }) { item ->
            VodCard(
                name = item.name,
                pic = item.pic,
                remarks = item.remarks,
                onClick = { onOpenDetail(item.sourceId, item.vodId) },
            )
        }
    }
}

@Composable
private fun PagerBar(vm: ListViewModel) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OutlinedButton(
                onClick = { vm.prevPage() },
                enabled = vm.page > 1 && !vm.loading,
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "上一页")
                Text("上一页", modifier = Modifier.padding(start = 4.dp))
            }
            Text(
                text = "第 ${vm.page} / ${vm.pageCount} 页",
                style = MaterialTheme.typography.titleSmall,
            )
            OutlinedButton(
                onClick = { vm.nextPage() },
                enabled = vm.page < vm.pageCount && !vm.loading,
            ) {
                Text("下一页", modifier = Modifier.padding(end = 4.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "下一页")
            }
        }
    }
}

@Composable
private fun EmptyHint(onOpenSettings: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "还没有数据源\n\n请到「设置 → 数据源管理」添加或同步",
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
