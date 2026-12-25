package com.youqu.vods.ui.search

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.EmptyBox
import com.youqu.vods.ui.components.NetImage
import com.youqu.vods.ui.components.PageTopBar
import com.youqu.vods.ui.components.PrimaryButton
import com.youqu.vods.ui.theme.AppTokens
import com.youqu.vods.ui.theme.LocalAppDark

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenDetail: (sourceId: String, vodId: String) -> Unit,
    vm: SearchViewModel = viewModel(factory = viewModelFactory {
        initializer { SearchViewModel(AppGraph.container.repo) }
    }),
) {
    val dark = LocalAppDark.current
    val cardSurface = if (dark) AppTokens.GlassDark else AppTokens.GlassLight
    val hairline = if (dark) AppTokens.HairlineDark else AppTokens.HairlineLight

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
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = vm.query,
                onValueChange = { vm.query = it },
                placeholder = { Text("片名 / 关键词") },
                leadingIcon = {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = AppTokens.AccentDark,
                        modifier = Modifier.size(20.dp),
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(AppTokens.RadiusPill),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = hairline,
                    focusedContainerColor = cardSurface,
                    unfocusedContainerColor = cardSurface,
                ),
                modifier = Modifier.weight(1f),
            )
            PrimaryButton(
                text = "搜索",
                onClick = { vm.search() },
                enabled = vm.query.isNotBlank() && !vm.searching,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        Text(
            text = "将同时在所有启用的数据源中搜索",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .padding(bottom = 4.dp),
        )

        when {
            vm.searching && vm.results.isEmpty() -> Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(color = AppTokens.AccentDark, modifier = Modifier.size(32.dp))
                Text(
                    text = "正在聚合搜索…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }

            vm.results.isEmpty() -> EmptyBox(
                text = if (vm.query.isBlank()) "输入片名开始搜索" else "没有结果，换个关键词试试",
            )

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                vm.results.forEach { r ->
                    item(key = "header_${r.source.id}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Spacer(
                                Modifier
                                    .padding(end = 8.dp)
                                    .size(width = 4.dp, height = 16.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        if (r.error != null) MaterialTheme.colorScheme.error
                                        else AppTokens.Accent,
                                    ),
                            )
                            Text(
                                text = buildString {
                                    append(r.source.name)
                                    if (r.error != null) append("（失败：${r.error}）")
                                    else append("（${r.page.items.size} 条）")
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (r.error != null) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurface,
                            )
                        }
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                color = AppTokens.AccentDark,
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = " 搜索中…",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchRow(name: String, pic: String, remarks: String, onClick: () -> Unit) {
    val dark = LocalAppDark.current
    val cardSurface = if (dark) AppTokens.GlassDark else AppTokens.GlassLight
    val hairline = if (dark) AppTokens.HairlineDark else AppTokens.HairlineLight
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, hairline, RoundedCornerShape(AppTokens.RadiusMd))
            .background(cardSurface, RoundedCornerShape(AppTokens.RadiusMd))
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NetImage(
            url = pic,
            desc = name,
            modifier = Modifier
                .size(60.dp, 84.dp)
                .clip(RoundedCornerShape(AppTokens.RadiusSm)),
        )
        Spacer(modifier = Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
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
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
