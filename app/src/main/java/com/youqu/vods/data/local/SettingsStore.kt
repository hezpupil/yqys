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

    /** 已检测到但还没安装的新版本号（0 = 无）；供首页/设置页显示「有新版本」提示 */
    private val _pendingUpdate = MutableStateFlow(prefs.getInt(KEY_PENDING_UPDATE, 0))
    val pendingUpdate: StateFlow<Int> = _pendingUpdate.asStateFlow()

    private val _lastCheckAt = MutableStateFlow(prefs.getLong(KEY_LAST_CHECK, 0L))
    val lastCheckAt: StateFlow<Long> = _lastCheckAt.asStateFlow()

    private val _sourcesUrl = MutableStateFlow(prefs.getString(KEY_SOURCES_URL, DEFAULT_SOURCES_URL).orEmpty())
    val sourcesUrl: StateFlow<String> = _sourcesUrl.asStateFlow()

    private val _autoSyncSources = MutableStateFlow(prefs.getBoolean(KEY_AUTO_SYNC, true))
    val autoSyncSources: StateFlow<Boolean> = _autoSyncSources.asStateFlow()

    /** 播放内核：0 = IJKPlayer（FFmpeg），1 = ExoPlayer */
    private val _playerEngine = MutableStateFlow(prefs.getInt(KEY_PLAYER_ENGINE, 0))
    val playerEngine: StateFlow<Int> = _playerEngine.asStateFlow()

    /** 主题模式：0 = 跟随系统，1 = 浅色，2 = 深色 */
    private val _themeMode = MutableStateFlow(prefs.getInt(KEY_THEME_MODE, DEFAULT_THEME_MODE))
    val themeMode: StateFlow<Int> = _themeMode.asStateFlow()

    private val _lastSyncAt = MutableStateFlow(prefs.getLong(KEY_LAST_SYNC, 0L))
    val lastSyncAt: StateFlow<Long> = _lastSyncAt.asStateFlow()

    fun setSourcesUrl(url: String) {
        _sourcesUrl.value = url.trim()
        prefs.edit().putString(KEY_SOURCES_URL, _sourcesUrl.value).apply()
    }

    fun setAutoSyncSources(enabled: Boolean) {
        _autoSyncSources.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_SYNC, enabled).apply()
    }

    fun markSynced(now: Long = System.currentTimeMillis()) {
        _lastSyncAt.value = now
        prefs.edit().putLong(KEY_LAST_SYNC, now).apply()
    }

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
        clearPendingUpdate()
    }

    /** 记录「发现新版本」，用于各页面的红点提示 */
    fun setPendingUpdate(code: Int) {
        _pendingUpdate.value = code
        prefs.edit().putInt(KEY_PENDING_UPDATE, code).apply()
    }

    fun clearPendingUpdate() {
        setPendingUpdate(0)
    }

    fun setPlayerEngine(code: Int) {
        _playerEngine.value = code
        prefs.edit().putInt(KEY_PLAYER_ENGINE, code).apply()
    }

    fun setThemeMode(mode: Int) {
        _themeMode.value = mode
        prefs.edit().putInt(KEY_THEME_MODE, mode).apply()
    }

    fun markChecked(now: Long = System.currentTimeMillis()) {
        _lastCheckAt.value = now
        prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
    }

    companion object {
        /** 默认在线更新地址 */
        const val DEFAULT_UPDATE_URL = "https://apps.yqnb.lol/update.json"

        /** 默认远程数据源地址 */
        const val DEFAULT_SOURCES_URL = "https://apps.yqnb.lol/sources.json"

        private const val KEY_URL = "update_url"
        private const val KEY_AUTO_CHECK = "auto_check"
        private const val KEY_IGNORED = "ignored_version"
        private const val KEY_PENDING_UPDATE = "pending_update"
        private const val KEY_LAST_CHECK = "last_check_at"
        private const val KEY_SOURCES_URL = "sources_url"
        private const val KEY_AUTO_SYNC = "auto_sync_sources"
        private const val KEY_PLAYER_ENGINE = "player_engine"
        private const val KEY_LAST_SYNC = "last_sync_at"
        private const val KEY_THEME_MODE = "theme_mode"

        /** 默认主题模式：跟随系统 */
        const val DEFAULT_THEME_MODE = 0
    }
}
