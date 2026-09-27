package com.youqu.vods.ui.source

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.youqu.vods.data.model.VodSource
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.EmptyBox
import com.youqu.vods.ui.components.PageTopBar
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 数据源管理：远程同步 + 手动增删改 / 启停 / 切换当前源 */
@Composable
fun SourceScreen(onBack: () -> Unit) {
    val container = AppGraph.container
    val sources by container.sourceStore.sources.collectAsStateWithLifecycle()
    val currentId by container.sourceStore.currentId.collectAsStateWithLifecycle()
    val remoteUrl by container.settings.sourcesUrl.collectAsStateWithLifecycle()
    val autoSync by container.settings.autoSyncSources.collectAsStateWithLifecycle()
    val lastSync by container.settings.lastSyncAt.collectAsStateWithLifecycle()

    var editing by remember { mutableStateOf<VodSource?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<VodSource?>(null) }
    var urlDraft by remember(remoteUrl) { mutableStateOf(remoteUrl) }
    var syncing by remember { mutableStateOf(false) }
    var syncMsg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxWidth()) {
        PageTopBar(title = "数据源管理", actions = {
            IconButton(onClick = { adding = true }) {
                Icon(Icons.Default.Add, contentDescription = "新增")
            }
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
        })

        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.CloudSync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "远程数据源",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    OutlinedTextField(
                        value = urlDraft,
                        onValueChange = { urlDraft = it },
                        label = { Text("远程地址（sources.json）") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(onClick = { container.settings.setSourcesUrl(urlDraft) }) {
                            Text("保存地址")
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    syncing = true
                                    syncMsg = null
                                    runCatching { container.repo.syncRemoteSources(urlDraft) }
                                        .onSuccess { (added, updated) ->
                                            syncMsg = "同步完成：新增 $added 个，更新 $updated 个"
                                        }
                                        .onFailure { e ->
                                            syncMsg = "同步失败：${e.message}"
                                        }
                                    syncing = false
                                }
                            },
                            enabled = !syncing,
                        ) {
                            Text(if (syncing) "同步中…" else "立即同步")
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "启动时自动同步",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = if (lastSync > 0L) {
                                    "上次同步：" + SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(lastSync))
                                } else {
                                    "尚未同步过"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Switch(checked = autoSync, onCheckedChange = { container.settings.setAutoSyncSources(it) })
                    }
                    if (syncMsg != null) {
                        Text(
                            text = syncMsg!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }

            Text(
                text = "支持只填域名（自动补全 /api.php/provide/vod）。点击条目设为当前源；带「远程」标记的来源由远程地址下发。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 10.dp),
            )
        }

        if (sources.isEmpty()) {
            EmptyBox("暂无数据源，点右上角 + 添加，或用上方「立即同步」拉取远程配置")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sources, key = { it.id }) { s ->
                    SourceRow(
                        source = s,
                        isCurrent = s.id == currentId,
                        onSelect = { if (s.enabled) container.sourceStore.setCurrent(s.id) },
                        onToggle = { container.sourceStore.toggle(s.id) },
                        onEdit = { editing = s },
                        onDelete = { deleting = s },
                    )
                }
            }
        }
    }

    if (adding) {
        SourceEditDialog(
            title = "新增数据源",
            initialName = "",
            initialApi = "",
            onConfirm = { name, api ->
                container.sourceStore.add(name, api)
                adding = false
            },
            onDismiss = { adding = false },
        )
    }
    editing?.let { s ->
        SourceEditDialog(
            title = if (s.remote) "查看远程数据源" else "编辑数据源",
            initialName = s.name,
            initialApi = s.api,
            onConfirm = { name, api ->
                container.sourceStore.update(s.copy(name = name, api = api))
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
    deleting?.let { s ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除数据源「${s.name}」？") },
            text = {
                Text(
                    if (s.remote) {
                        "这是远程下发的数据源，删除后下次同步会重新出现。可改为关闭开关来停用它。"
                    } else {
                        "删除后该源的相关内容将无法访问。"
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    container.sourceStore.remove(s.id)
                    deleting = null
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun SourceRow(
    source: VodSource,
    isCurrent: Boolean,
    onSelect: () -> Unit,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            RadioButton(selected = isCurrent, onClick = onSelect)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = source.name + if (isCurrent) "（当前）" else "",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (source.remote) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.padding(start = 6.dp),
                        ) {
                            Text(
                                text = "远程",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = source.api,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Switch(checked = source.enabled, onCheckedChange = { onToggle() })
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = "编辑", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "删除", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SourceEditDialog(
    title: String,
    initialName: String,
    initialApi: String,
    onConfirm: (name: String, api: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var api by remember { mutableStateOf(initialApi) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = api,
                    onValueChange = { api = it },
                    label = { Text("接口地址") },
                    placeholder = { Text("http://caiji.example.com/api.php/provide/vod") },
                    singleLine = true,
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (err != null) {
                    Text(
                        err!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isBlank() || api.isBlank()) {
                    err = "名称和接口地址不能为空"
                } else {
                    onConfirm(name, api)
                }
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
