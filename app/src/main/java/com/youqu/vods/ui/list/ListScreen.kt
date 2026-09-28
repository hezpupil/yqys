package com.youqu.vods.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import com.youqu.vods.ui.components.EmptyBox
import com.youqu.vods.ui.components.ErrorBox
import com.youqu.vods.ui.components.LoadingBox
import com.youqu.vods.ui.components.PageTopBar
import com.youqu.vods.ui.components.VodCard
import com.youqu.vods.ui.home.HomeViewModel

/** 列表页：顶部多级筛选（类型 / 年份 / 地区 / 时间排序）+ 网格 + 翻页 */
@Composable
fun ListScreen(
    onOpenDetail: (sourceId: String, vodId: String) -> Unit,
    onOpenSettings: () -> Unit,
    pendingTypeId: String? = null,
    onConsumePending: () -> Unit = {},
    vm: ListViewModel = viewModel(factory = viewModelFactory {
        initializer {
            ListViewModel(
                AppGraph.container.repo,
                AppGraph.container.sourceStore,
                AppGraph.container.sourceHealth,
            )
        }
    }),
) {
    val sources by AppGraph.container.sourceStore.sources.collectAsStateWithLifecycle()
    val currentId by AppGraph.container.sourceStore.currentId.collectAsStateWithLifecycle()

    LaunchedEffect(currentId, sources) {
        vm.ensure(currentId)
    }
    LaunchedEffect(pendingTypeId) {
        if (pendingTypeId != null) {
            vm.applyPendingType(pendingTypeId)
            onConsumePending()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(title = "列表")

        when {
            vm.loading && vm.items.isEmpty() -> LoadingBox()
            vm.error != null -> ErrorBox(message = vm.error!!, onRetry = { vm.refresh() })
            vm.currentSource == null -> EmptyHint(onOpenSettings)
            else -> Column(modifier = Modifier.fillMaxSize()) {
                FilterPanel(vm)
                if (vm.items.isEmpty() && !vm.loading) {
                    EmptyBox(text = "当前筛选条件下没有内容\n试试放宽年份或地区")
                } else {
                    ListGrid(vm, onOpenDetail, modifier = Modifier.weight(1f))
                }
                PagerBar(vm)
            }
        }
    }
}

/** 类型（两级）/ 年份 / 地区 / 排序 筛选行，每行横向滚动 */
@Composable
private fun FilterPanel(vm: ListViewModel) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
    ) {
        // 一级分类
        FilterRow(label = "类型") {
            item {
                FilterChip(
                    label = "全部",
                    selected = vm.selectedTopId == null,
                    onClick = { vm.selectTop(null) },
                )
            }
            items(vm.topCategories, key = { it.typeId }) { c ->
                FilterChip(
                    label = c.typeName,
                    selected = vm.selectedTopId == c.typeId,
                    onClick = { vm.selectTop(c.typeId) },
                )
            }
        }
        // 二级分类（选中一级且它下面有子分类时才出现；选它即只看该子分类）
        if (vm.subCategories.isNotEmpty()) {
            FilterRow(label = "子类") {
                item {
                    FilterChip(
                        label = "全部",
                        selected = vm.selectedSubId == null,
                        onClick = { vm.selectSub(null) },
                    )
                }
                items(vm.subCategories, key = { it.typeId }) { c ->
                    FilterChip(
                        label = c.typeName,
                        selected = vm.selectedSubId == c.typeId,
                        onClick = { vm.selectSub(c.typeId) },
                    )
                }
            }
        }
        FilterRow(label = "年份") {
            item {
                FilterChip(
                    label = "全部",
                    selected = vm.filter.year.isEmpty(),
                    onClick = { vm.setYear(null) },
                )
            }
            items(HomeViewModel.years()) { y ->
                FilterChip(
                    label = y,
                    selected = vm.filter.year == y,
                    onClick = { vm.setYear(y) },
                )
            }
        }
        FilterRow(label = "地区") {
            item {
                FilterChip(
                    label = "全部",
                    selected = vm.filter.area.isEmpty(),
                    onClick = { vm.setArea(null) },
                )
            }
            items(HomeViewModel.AREAS) { a ->
                FilterChip(
                    label = a,
                    selected = vm.filter.area == a,
                    onClick = { vm.setArea(a) },
                )
            }
        }
        FilterRow(label = "排序") {
            item {
                FilterChip(
                    label = "最新优先",
                    selected = vm.filter.newestFirst,
                    onClick = { vm.setNewestFirst(true) },
                )
            }
            item {
                FilterChip(
                    label = "最早优先",
                    selected = !vm.filter.newestFirst,
                    onClick = { vm.setNewestFirst(false) },
                )
            }
        }
    }
}

@Composable
private fun FilterRow(
    label: String,
    chips: LazyListScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(34.dp),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
            modifier = Modifier.weight(1f),
            content = chips,
        )
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        color = bg,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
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
        modifier = modifier.fillMaxWidth(),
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
                .padding(horizontal = 16.dp, vertical = 6.dp),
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
