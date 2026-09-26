package com.youqu.vods.ui.search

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.EmptyBox
import com.youqu.vods.ui.components.NetImage
import com.youqu.vods.ui.components.PageTopBar

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenDetail: (sourceId: String, vodId: String) -> Unit,
    vm: SearchViewModel = viewModel(factory = viewModelFactory {
        initializer { SearchViewModel(AppGraph.container.repo) }
    }),
) {
    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = "聚合搜索",
            actions = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = vm.query,
                onValueChange = { vm.query = it },
                placeholder = { Text("片名 / 关键词") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .padding(start = 10.dp)
                    .clickable { vm.search() },
            ) {
                Text(
                    text = "搜索",
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
        }
        Text(
            text = "将同时在所有启用的数据源中搜索",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        if (vm.results.isEmpty() && !vm.searching) {
            EmptyBox(text = if (vm.query.isBlank()) "输入片名开始搜索" else "没有结果，换个关键词试试")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                vm.results.forEach { r ->
                    item(key = "header_${r.source.id}") {
                        Text(
                            text = buildString {
                                append(r.source.name)
                                if (r.error != null) append("（失败：${r.error}）")
                                else append("（${r.page.items.size} 条）")
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = if (r.error != null) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(r.page.items, key = { "${r.source.id}:${it.vodId}" }) { item ->
                        SearchRow(
                            name = item.name,
                            pic = item.pic,
                            remarks = item.remarks,
                            onClick = { onOpenDetail(item.sourceId, item.vodId) },
                        )
                    }
                }
                if (vm.searching) {
                    item {
                        Text(
                            text = "搜索中…",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchRow(name: String, pic: String, remarks: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NetImage(
            url = pic,
            desc = name,
            modifier = Modifier
                .size(76.dp, 106.dp)
                .clip(RoundedCornerShape(6.dp)),
        )
        Spacer(modifier = Modifier.size(10.dp))
        Column {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (remarks.isNotBlank()) {
                Text(
                    text = remarks,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
