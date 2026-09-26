package com.youqu.vods.ui.update

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.youqu.vods.data.model.UpdateInfo
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.components.PageTopBar

@Composable
fun updateViewModel(): UpdateViewModel = viewModel(
    factory = viewModelFactory {
        initializer {
            UpdateViewModel(AppGraph.container.updater, AppGraph.container.settings)
        }
    },
)

/** 在线更新页：配置更新地址、检查更新、下载安装 */
@Composable
fun UpdateScreen(onBack: () -> Unit) {
    val vm = updateViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val url by vm.updateUrl.collectAsStateWithLifecycle()
    val autoCheck by vm.autoCheck.collectAsStateWithLifecycle()

    var urlDraft by remember(url) { mutableStateOf(url) }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(title = "在线更新", actions = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
        })

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            InfoCard(
                title = "当前版本",
                value = "${vm.currentVersionName}（${vm.currentVersionCode}）",
            )
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("启动时自动检查更新", style = MaterialTheme.typography.titleMedium)
                    Text(
                        vm.lastCheckText(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = autoCheck, onCheckedChange = { vm.setAutoCheck(it) })
            }

            Spacer(Modifier.height(16.dp))
            Text("更新地址（update.json）", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = urlDraft,
                onValueChange = { urlDraft = it },
                placeholder = { Text("https://your-domain.com/youqu/update.json") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { vm.setUpdateUrl(urlDraft) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("保存更新地址") }
            Text(
                "服务端需返回 JSON：versionCode / versionName / apkUrl / changelog / size / force / md5",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { vm.check(manual = true) },
                enabled = !state.checking && !state.downloading,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (state.checking) "检查中…" else "检查更新") }

            if (state.downloading) {
                Spacer(Modifier.height(14.dp))
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "下载中 ${(state.progress * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            if (state.lastResultText.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    state.lastResultText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            state.error?.let { err ->
                Spacer(Modifier.height(10.dp))
                Text(err, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }

            state.info?.let { info ->
                Spacer(Modifier.height(18.dp))
                UpdateDetailCard(
                    info = info,
                    sizeText = vm.sizeText(info),
                    newer = vm.hasNewer(info),
                    hasFile = state.apkFile != null,
                    onDownload = { vm.downloadAndInstall() },
                    onInstall = { vm.installNow() },
                )
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, value: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun UpdateDetailCard(
    info: UpdateInfo,
    sizeText: String,
    newer: Boolean,
    hasFile: Boolean,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("最新版本 ${info.versionName}（${info.versionCode}）", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "安装包大小 $sizeText",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (info.changelog.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text("更新内容", style = MaterialTheme.typography.labelLarge)
                Text(
                    info.changelog,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(14.dp))
            if (!newer) {
                Text(
                    "已安装的版本不低于该版本，无需更新",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (hasFile) {
                Button(onClick = onInstall, modifier = Modifier.fillMaxWidth()) { Text("安装已下载的包") }
            } else {
                Button(onClick = onDownload, modifier = Modifier.fillMaxWidth()) { Text("下载并更新") }
            }
        }
    }
}

/** 启动时发现新版本弹出的更新对话框 */
@Composable
fun UpdateDialog(vm: UpdateViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val info = state.info ?: return
    AlertDialog(
        onDismissRequest = { if (!info.force) vm.dismissDialog() },
        title = { Text("发现新版本 ${info.versionName}") },
        text = {
            Column {
                if (info.changelog.isNotBlank()) {
                    Text(info.changelog, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                }
                if (state.downloading) {
                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "下载中 ${(state.progress * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        "大小 ${vm.sizeText(info)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (state.apkFile != null) vm.installNow() else vm.downloadAndInstall() },
                enabled = !state.downloading,
            ) {
                Text(if (state.apkFile != null) "安装" else "立即更新")
            }
        },
        dismissButton = {
            Row {
                if (!info.force) {
                    TextButton(onClick = { vm.ignoreThisVersion() }) { Text("忽略此版本") }
                }
                TextButton(onClick = { vm.dismissDialog() }) { Text("稍后") }
            }
        },
    )
}
