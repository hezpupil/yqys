package com.youqu.vods.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.youqu.vods.data.model.VodSource
import com.youqu.vods.data.repo.ProbeResult
import com.youqu.vods.ui.theme.AppTokens
import com.youqu.vods.ui.theme.LocalAppDark

/**
 * 数据源按测速结果升序排列：
 *   已测速成功（耗时从小到大） → 未测速 → 测速失败（排在最后）
 * 同档内保持原始顺序，排序稳定。
 */
fun sortSourcesByLatency(
    sources: List<VodSource>,
    results: Map<String, ProbeResult>,
): List<VodSource> {
    return sources
        .mapIndexed { index, source -> index to source }
        .sortedWith(
            compareBy<Pair<Int, VodSource>> { (_, s) ->
                val r = results[s.id]
                when {
                    r == null -> 1
                    r.ok && r.latencyMs != null -> 0
                    else -> 2
                }
            }
                .thenBy { (_, s) -> results[s.id]?.latencyMs ?: 0L }
                .thenBy { (index, _) -> index }
        )
        .map { it.second }
}

/** 数据源列表说明行：当前是否测速中、已测速数量、最快耗时 */
@Composable
fun SourcePickerCaption(
    sources: List<VodSource>,
    results: Map<String, ProbeResult>,
    checking: Boolean,
    modifier: Modifier = Modifier,
) {
    val measured = results.values.filter { it.ok && it.latencyMs != null }.mapNotNull { it.latencyMs }
    val failed = results.values.count { !it.ok }
    val text = buildString {
        if (checking) {
            append("正在测速…")
        } else {
            append("按速度升序 · 已测速 ${measured.size}/${sources.size}")
        }
        if (measured.isNotEmpty()) append(" · 最快 ${measured.min()} ms")
        if (failed > 0) append(" · $failed 个失败排在末尾")
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** 数据源列表（设置页与首页切换弹窗共用）：测速升序、失败源置底且可直接点击选择 */
@Composable
fun SourcePickerList(
    sources: List<VodSource>,
    currentId: String?,
    results: Map<String, ProbeResult>,
    checking: Boolean,
    onSelect: (VodSource) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sorted = sortSourcesByLatency(sources, results)
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(sorted, key = { it.id }) { s ->
            SourceOptionRow(
                source = s,
                selected = s.id == currentId,
                probe = results[s.id],
                checking = checking,
                onClick = { onSelect(s) },
            )
        }
    }
}

/** 单个数据源行：名称 / 来源标签 / 接口地址 / 测速结果 */
@Composable
private fun SourceOptionRow(
    source: VodSource,
    selected: Boolean,
    probe: ProbeResult?,
    checking: Boolean,
    onClick: () -> Unit,
) {
    val dark = LocalAppDark.current
    val failed = probe != null && !probe.ok
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer
    else if (dark) AppTokens.GlassDark else AppTokens.GlassLight
    val stroke = if (selected) MaterialTheme.colorScheme.primary
    else if (dark) AppTokens.HairlineDark else AppTokens.HairlineLight
    Surface(
        color = bg,
        shape = RoundedCornerShape(AppTokens.RadiusLg),
        border = androidx.compose.foundation.BorderStroke(1.dp, stroke),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = source.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else if (failed) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Surface(
                    color = if (selected) MaterialTheme.colorScheme.surface
                    else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = if (source.remote) "远程下发" else "本地配置",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Text(
                    text = source.api,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            val latencyText = when {
                probe == null -> if (checking) "测速中" else "未测速"
                !probe.ok -> "测速失败"
                probe.latencyMs != null -> "${probe.latencyMs} ms"
                else -> "可用"
            }
            Surface(
                color = if (selected) MaterialTheme.colorScheme.surface
                else if (failed) MaterialTheme.colorScheme.surfaceVariant
                else MaterialTheme.colorScheme.primaryContainer,
                shape = AppTokens.PillShape,
            ) {
                Text(
                    text = latencyText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else if (failed) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            if (selected) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = "当前使用",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
