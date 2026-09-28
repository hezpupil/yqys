package com.youqu.vods.ui.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youqu.vods.data.local.SettingsStore
import com.youqu.vods.data.model.UpdateInfo
import com.youqu.vods.data.update.AppUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class UpdateViewModel(
    private val updater: AppUpdater,
    private val settings: SettingsStore,
) : ViewModel() {

    data class UiState(
        val checking: Boolean = false,
        val downloading: Boolean = false,
        val progress: Float = 0f,
        val info: UpdateInfo? = null,
        val apkFile: File? = null,
        val error: String? = null,
        val toast: String? = null,
        /** 有新版本待展示（供启动时弹窗使用） */
        val pendingDialog: Boolean = false,
        val lastResultText: String = "",
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    val updateUrl: StateFlow<String> = settings.updateUrl
    val autoCheck: StateFlow<Boolean> = settings.autoCheck
    val lastCheckAt: StateFlow<Long> = settings.lastCheckAt

    val currentVersionName: String get() = updater.currentVersionName()
    val currentVersionCode: Long get() = updater.currentVersionCode()

    fun hasNewer(info: UpdateInfo): Boolean =
        info.valid && info.versionCode > updater.currentVersionCode()

    fun setUpdateUrl(url: String) = settings.setUpdateUrl(url)
    fun setAutoCheck(enabled: Boolean) = settings.setAutoCheck(enabled)

    /**
     * @param manual true = 用户手动点击（总是提示结果）
     * @param popup  false = 只更新页面数据，不弹更新对话框（更新页自己会展示详情卡片）
     */
    fun check(manual: Boolean, popup: Boolean = true) {
        if (_state.value.checking || _state.value.downloading) return
        viewModelScope.launch {
            _state.value = _state.value.copy(checking = true, error = null, toast = null)
            val url = settings.updateUrl.value
            runCatching { updater.fetch(url) }
                .onSuccess { info ->
                    settings.markChecked()
                    if (!info.valid) {
                        _state.value = _state.value.copy(
                            checking = false,
                            error = "更新信息格式不正确（缺少 versionCode / apkUrl）",
                        )
                        return@launch
                    }
                    val newer = hasNewer(info)
                    val ignored = info.versionCode == settings.ignoredVersion.value
                    if (newer) settings.setPendingUpdate(info.versionCode) else settings.clearPendingUpdate()
                    _state.value = _state.value.copy(
                        checking = false,
                        info = info,
                        pendingDialog = popup && newer && (!ignored || manual),
                        lastResultText = if (newer) {
                            "发现新版本 ${info.versionName}（${info.versionCode}）"
                        } else {
                            "当前已是最新版本 ${currentVersionName}（${currentVersionCode}）"
                        },
                        toast = if (manual && !newer) "当前已是最新版本" else null,
                    )
                }
                .onFailure { e ->
                    settings.markChecked()
                    val msg = e.message ?: "检查更新失败"
                    _state.value = _state.value.copy(
                        checking = false,
                        error = if (manual) msg else null,
                        lastResultText = if (manual) msg else "",
                    )
                }
        }
    }

    /** 下载并（若已有安装权限）直接调起安装 */
    fun downloadAndInstall() {
        val info = _state.value.info ?: return
        if (_state.value.downloading) return
        viewModelScope.launch {
            _state.value = _state.value.copy(downloading = true, progress = 0f, error = null)
            runCatching { updater.download(info) { p -> _state.value = _state.value.copy(progress = p) } }
                .onSuccess { file ->
                    _state.value = _state.value.copy(downloading = false, progress = 1f, apkFile = file)
                    if (updater.canInstallPackages()) {
                        runCatching { updater.install(file) }
                            .onFailure { e ->
                                _state.value = _state.value.copy(error = "调起安装失败：${e.message}")
                            }
                    } else {
                        updater.openInstallPermissionSetting()
                        _state.value = _state.value.copy(toast = "请先开启「允许安装未知应用」")
                    }
                }
                .onFailure { e ->
                    _state.value = _state.value.copy(
                        downloading = false,
                        progress = 0f,
                        error = e.message ?: "下载失败",
                    )
                }
        }
    }

    /** 已下载完成，手动点「安装」 */
    fun installNow() {
        val file = _state.value.apkFile ?: return
        if (updater.canInstallPackages()) {
            runCatching { updater.install(file) }
                .onFailure { e -> _state.value = _state.value.copy(error = "调起安装失败：${e.message}") }
        } else {
            updater.openInstallPermissionSetting()
        }
    }

    fun ignoreThisVersion() {
        val code = _state.value.info?.versionCode ?: return
        settings.ignoreVersion(code)
        dismissDialog()
    }

    fun dismissDialog() {
        _state.value = _state.value.copy(pendingDialog = false)
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    fun consumeToast() {
        _state.value = _state.value.copy(toast = null)
    }

    fun lastCheckText(): String {
        val t = lastCheckAt.value
        if (t <= 0L) return "从未检查"
        return "上次检查：" + SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(t))
    }

    fun sizeText(info: UpdateInfo): String = if (info.size > 0) {
        "%.1f MB".format(info.size / 1024f / 1024f)
    } else {
        "未知大小"
    }
}
