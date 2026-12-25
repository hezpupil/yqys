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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.EmptyBox
import com.youqu.vods.ui.components.EmptySourcesCard
import com.youqu.vods.ui.components.ErrorBox
import com.youqu.vods.ui.components.PageTopBar
import com.youqu.vods.ui.components.SectionHeader
import com.youqu.vods.ui.components.SkeletonCard
import com.youqu.vods.ui.components.SourcePickerCaption
import com.youqu.vods.ui.components.SourcePickerList
import com.youqu.vods.ui.components.VodCard
import com.youqu.vods.ui.theme.AppTokens
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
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
    val container = AppGraph.container
    val sources by container.sourceStore.sources.collectAsStateWithLifecycle()
    val currentId by container.sourceStore.currentId.collectAsStateWithLifecycle()
    val results by container.sourceHealth.results.collectAsStateWithLifecycle()
    val checking by container.sourceHealth.checking.collectAsStateWithLifecycle()
    val pendingUpdate by container.settings.pendingUpdate.collectAsStateWithLifecycle()
    val hasUpdate = pendingUpdate > container.updater.currentVersionCode()
    val enabled = sources.filter { it.enabled }.ifEmpty { sources }
    val currentSource = sources.firstOrNull { it.id == currentId }

    var showSourceSheet by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(currentId, sources) {
        vm.ensure(currentId)
    }
    LaunchedEffect(showSourceSheet) {
        if (showSourceSheet) container.sourceHealth.checkAll(sources)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = "友趣影视",
            actions = {
                if (hasUpdate) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = AppTokens.PillShape,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .clickable(onClick = onOpenUpdate),
                    ) {
                        Text(
                            text = "有新版本",
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
                // 首页切换源站入口：显示当前站点名 + 测速结果弹窗
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = AppTokens.PillShape,
                    modifier = Modifier
                        .padding(end = 2.dp)
                        .clickable { showSourceSheet = true },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    ) {
                        Text(
                            text = currentSource?.name ?: "切换源站",
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 92.dp),
                        )
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = "切换源站",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Default.Search, contentDescription = "搜索")
                }
            },
        )

        when {
            vm.loading -> HomeSkeleton()
            vm.error != null -> ErrorBox(message = vm.error!!, onRetry = { vm.refresh() })
            vm.currentSource == null -> EmptySourcesCard(onOpenSettings)
            vm.sections.isEmpty() -> EmptyBox(text = "该站点暂无内容")
            else -> SectionList(
                sections = vm.sections,
                onOpenDetail = onOpenDetail,
                onOpenCategory = onOpenCategory,
            )
        }
    }

    if (showSourceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSourceSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "切换数据源",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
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
                    IconButton(onClick = { showSourceSheet = false }) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }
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
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                ) {
                    SourcePickerCaption(
                        sources = enabled,
                        results = results,
                        checking = checking,
                        modifier = Modifier.weight(1f),
                    )
                }
                SourcePickerList(
                    sources = enabled,
                    currentId = currentId,
                    results = results,
                    checking = checking,
                    onSelect = { s ->
                        showSourceSheet = false
                        container.sourceHealth.markPicked(s.id)
                        container.sourceStore.setCurrent(s.id)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                )
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

/** 首页加载骨架，覆盖加载态且避免整页空白 */
@Composable
private fun HomeSkeleton() {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        repeat(4) { s ->
            item(key = "sk_head_$s") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(
                        Modifier
                            .padding(end = 8.dp)
                            .size(width = 4.dp, height = 18.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    Spacer(
                        Modifier
                            .size(width = 96.dp, height = 16.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                }
            }
            items(2) { r ->
                Row(modifier = Modifier.padding(horizontal = 6.dp)) {
                    repeat(3) {
                        SkeletonCard(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** 电影 / 电视剧 / 综艺 / 动漫 四个分区，每区最新 6 条 */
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
                SectionHeader(
                    title = sec.title,
                    moreText = if (sec.typeId != null) "更多 ›" else null,
                    onMore = sec.typeId?.let { tid -> { onOpenCategory(tid) } },
                )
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
