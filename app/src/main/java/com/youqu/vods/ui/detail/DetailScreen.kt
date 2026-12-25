package com.youqu.vods.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.ErrorBox
import com.youqu.vods.ui.components.LoadingBox
import com.youqu.vods.ui.components.NetImage
import com.youqu.vods.ui.components.PageTopBar
import com.youqu.vods.ui.components.PrimaryButton
import com.youqu.vods.ui.theme.AppTokens
import com.youqu.vods.ui.theme.LocalAppDark
import com.youqu.vods.util.Fmt

@Composable
fun DetailScreen(
    sourceId: String,
    vodId: String,
    onBack: () -> Unit,
    onPlay: (groupIndex: Int, episodeIndex: Int) -> Unit,
    vm: DetailViewModel = viewModel(
        key = "detail_${sourceId}_$vodId",
        factory = viewModelFactory {
            initializer {
                DetailViewModel(
                    sourceId,
                    vodId,
                    AppGraph.container.repo,
                    AppGraph.container.favoriteStore,
                    AppGraph.container.historyStore,
                )
            }
        },
    ),
) {
    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = "详情",
            actions = {
                IconButton(onClick = { vm.toggleFavorite() }) {
                    Icon(
                        imageVector = if (vm.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "收藏",
                        tint = if (vm.isFavorite) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            },
        )

        when {
            vm.loading -> LoadingBox()
            vm.error != null -> ErrorBox(message = vm.error!!, onRetry = { vm.load() })
            else -> DetailBody(vm = vm, onPlay = onPlay)
        }
    }
}

@Composable
private fun DetailBody(vm: DetailViewModel, onPlay: (Int, Int) -> Unit) {
    val d = vm.detail ?: return
    var groupIndex by remember { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf(false) }
    val dark = LocalAppDark.current
    val cardSurface = if (dark) AppTokens.GlassDark else AppTokens.GlassLight
    val hairline = if (dark) AppTokens.HairlineDark else AppTokens.HairlineLight

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppTokens.RadiusLg))
                    .background(cardSurface, RoundedCornerShape(AppTokens.RadiusLg))
                    .border(1.dp, hairline, RoundedCornerShape(AppTokens.RadiusLg))
                    .padding(12.dp),
            ) {
                NetImage(
                    url = d.pic,
                    desc = d.name,
                    modifier = Modifier
                        .width(116.dp)
                        .height(164.dp)
                        .clip(RoundedCornerShape(AppTokens.RadiusMd)),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = d.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        InfoTag(d.typeName)
                        InfoTag(d.year)
                        InfoTag(d.area)
                        if (d.remarks.isNotBlank()) InfoTag(d.remarks, highlight = true)
                    }
                    val history = vm.history()
                    if (history != null && history.positionMs > 0) {
                        Text(
                            text = "上次看到 ${history.episodeName} ${Fmt.formatMs(history.positionMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton(
                        text = if (history != null && history.positionMs > 0) "继续播放" else "立即播放",
                        onClick = {
                            val gi = history?.groupIndex ?: 0
                            val ei = history?.episodeIndex ?: 0
                            vm.touchHistory(gi, ei)
                            onPlay(gi, ei)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (d.content.isNotBlank()) {
            item {
                Surface(
                    color = cardSurface,
                    shape = RoundedCornerShape(AppTokens.RadiusMd),
                    border = androidx.compose.foundation.BorderStroke(1.dp, hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded },
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "简介",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (expanded) d.content
                            else d.content.take(120) + if (d.content.length > 120) "…" else "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        item {
            SectionBar(title = "播放线路")
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(d.groups.size) { i ->
                    val selected = i == groupIndex
                    val bg = if (selected) MaterialTheme.colorScheme.primary
                    else cardSurface
                    val fg = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                    val stroke = if (selected) MaterialTheme.colorScheme.primary else hairline
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(AppTokens.PillShape)
                            .background(bg, AppTokens.PillShape)
                            .border(1.dp, stroke, AppTokens.PillShape)
                            .clickable { groupIndex = i }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = d.groups[i].from,
                            color = fg,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        val group = d.groups.getOrNull(groupIndex)
        if (group != null) {
            item {
                SectionBar(title = "选集 · 共 ${group.episodes.size} 集")
            }
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    group.episodes.forEachIndexed { index, ep ->
                        EpisodeButton(
                            text = ep.name.ifBlank { "第${index + 1}集" },
                            selected = false,
                            onClick = {
                                vm.touchHistory(groupIndex, index)
                                onPlay(groupIndex, index)
                            },
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun SectionBar(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(
                    color = AppTokens.Accent,
                    start = Offset(0f, size.height - 2.dp.toPx()),
                    end = Offset(72.dp.toPx(), size.height - 2.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                )
            }
            .padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun InfoTag(value: String, highlight: Boolean = false) {
    if (value.isBlank()) return
    val bg = if (highlight) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun EpisodeButton(text: String, selected: Boolean, onClick: () -> Unit) {
    val dark = LocalAppDark.current
    val bg = if (selected) MaterialTheme.colorScheme.primary
    else if (dark) AppTokens.GlassDark else AppTokens.GlassLight
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary
    else MaterialTheme.colorScheme.onSurface
    val stroke = if (selected) MaterialTheme.colorScheme.primary
    else if (dark) AppTokens.HairlineDark else AppTokens.HairlineLight
    Row(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(AppTokens.RadiusSm))
            .background(bg, RoundedCornerShape(AppTokens.RadiusSm))
            .border(1.dp, stroke, RoundedCornerShape(AppTokens.RadiusSm))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
        Spacer(Modifier.width(2.dp))
        Icon(
            Icons.Default.PlayArrow,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.onPrimary else AppTokens.AccentDark,
            modifier = Modifier.size(14.dp),
        )
    }
}
