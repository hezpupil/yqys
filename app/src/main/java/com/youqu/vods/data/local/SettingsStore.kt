package com.youqu.vods.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 应用设置：在线更新地址、启动时自动检查、已忽略的版本、上次检查时间。
 *
 * 更新地址默认留空，需用户自行填写自己的服务端 update.json 地址。
 */
class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("youqu_settings", Context.MODE_PRIVATE)

    private val _updateUrl = MutableStateFlow(prefs.getString(KEY_URL, DEFAULT_UPDATE_URL).orEmpty())
    val updateUrl: StateFlow<String> = _updateUrl.asStateFlow()

    private val _autoCheck = MutableStateFlow(prefs.getBoolean(KEY_AUTO_CHECK, true))
    val autoCheck: StateFlow<Boolean> = _autoCheck.asStateFlow()

    private val _ignoredVersion = MutableStateFlow(prefs.getInt(KEY_IGNORED, 0))
    val ignoredVersion: StateFlow<Int> = _ignoredVersion.asStateFlow()

    private val _lastCheckAt = MutableStateFlow(prefs.getLong(KEY_LAST_CHECK, 0L))
    val lastCheckAt: StateFlow<Long> = _lastCheckAt.asStateFlow()

    fun setUpdateUrl(url: String) {
        _updateUrl.value = url.trim()
        prefs.edit().putString(KEY_URL, _updateUrl.value).apply()
    }

    fun setAutoCheck(enabled: Boolean) {
        _autoCheck.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_CHECK, enabled).apply()
    }

    fun ignoreVersion(code: Int) {
        _ignoredVersion.value = code
        prefs.edit().putInt(KEY_IGNORED, code).apply()
    }

    fun markChecked(now: Long = System.currentTimeMillis()) {
        _lastCheckAt.value = now
        prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
    }

    companion object {
        /** 默认留空：请在「我的 → 在线更新」里填写自己的 update.json 地址 */
        const val DEFAULT_UPDATE_URL = ""

        private const val KEY_URL = "update_url"
        private const val KEY_AUTO_CHECK = "auto_check"
        private const val KEY_IGNORED = "ignored_version"
        private const val KEY_LAST_CHECK = "last_check_at"
    }
}
