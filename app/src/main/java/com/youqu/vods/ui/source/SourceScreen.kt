package com.youqu.vods.ui.source

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.youqu.vods.data.model.VodSource
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.EmptyBox
import com.youqu.vods.ui.components.PageTopBar

/** 数据源管理：新增 / 编辑 / 启停 / 删除 / 切换当前源 */
@Composable
fun SourceScreen(onBack: () -> Unit) {
    val container = AppGraph.container
    val sources by container.sourceStore.sources.collectAsStateWithLifecycle()
    val currentId by container.sourceStore.currentId.collectAsStateWithLifecycle()

    var editing by remember { mutableStateOf<VodSource?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<VodSource?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(title = "数据源管理", actions = {
            IconButton(onClick = { adding = true }) {
                Icon(Icons.Default.Add, contentDescription = "新增")
            }
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
        })
        Text(
            text = "填写 MacCMS V10 JSON 接口地址，支持只填域名（自动补全 /api.php/provide/vod）。点击条目设为当前源。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        if (sources.isEmpty()) {
            EmptyBox("暂无数据源，点右上角 + 添加")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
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
            title = "编辑数据源",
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
            text = { Text("删除后该源的相关内容将无法访问。") },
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
                Text(
                    text = source.name + if (isCurrent) "（当前）" else "",
                    style = MaterialTheme.typography.titleSmall,
                )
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
