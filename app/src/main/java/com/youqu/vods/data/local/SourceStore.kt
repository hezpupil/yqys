package com.youqu.vods.data.local

import android.content.Context
import com.youqu.vods.data.model.VodSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/** 多数据源配置存储（SharedPreferences + JSON） */
class SourceStore(context: Context) {

    private val prefs = context.getSharedPreferences("youqu_sources", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }

    private val _sources = MutableStateFlow(load())
    val sources: StateFlow<List<VodSource>> = _sources.asStateFlow()

    private val _currentId = MutableStateFlow(prefs.getString(KEY_CURRENT, null))
    val currentId: StateFlow<String?> = _currentId.asStateFlow()

    private fun load(): List<VodSource> = runCatching {
        val raw = prefs.getString(KEY_LIST, null) ?: return emptyList()
        json.decodeFromString<List<VodSource>>(raw)
    }.getOrDefault(emptyList())

    private fun persist() {
        prefs.edit()
            .putString(KEY_LIST, json.encodeToString(_sources.value))
            .putString(KEY_CURRENT, _currentId.value)
            .apply()
    }

    fun add(name: String, api: String): VodSource {
        val s = VodSource(
            id = UUID.randomUUID().toString().replace("-", "").take(16),
            name = name.trim(),
            api = api.trim(),
        )
        val list = _sources.value.toMutableList()
        list.add(s)
        _sources.value = list
        if (_currentId.value == null) _currentId.value = s.id
        persist()
        return s
    }

    fun update(source: VodSource) {
        _sources.value = _sources.value.map { if (it.id == source.id) source else it }
        persist()
    }

    fun remove(id: String) {
        _sources.value = _sources.value.filterNot { it.id == id }
        if (_currentId.value == id) _currentId.value = _sources.value.firstOrNull()?.id
        persist()
    }

    fun toggle(id: String) {
        _sources.value = _sources.value.map { if (it.id == id) it.copy(enabled = !it.enabled) else it }
        persist()
    }

    fun setCurrent(id: String) {
        _currentId.value = id
        persist()
    }

    /** 当前选中源；未选中时回退到第一个启用的源 */
    fun current(): VodSource? =
        _sources.value.find { it.id == _currentId.value }
            ?: _sources.value.firstOrNull { it.enabled }
            ?: _sources.value.firstOrNull()

    fun byId(id: String): VodSource? = _sources.value.find { it.id == id }

    companion object {
        private const val KEY_LIST = "list"
        private const val KEY_CURRENT = "current"
    }
}
