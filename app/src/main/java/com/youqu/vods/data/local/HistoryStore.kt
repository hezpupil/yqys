package com.youqu.vods.data.local

import android.content.Context
import com.youqu.vods.data.model.HistoryItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 观看历史存储（按最后观看时间倒序，最多 100 条） */
class HistoryStore(context: Context) {

    private val prefs = context.getSharedPreferences("youqu_history", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<HistoryItem>> = _items.asStateFlow()

    private fun load(): List<HistoryItem> = runCatching {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        json.decodeFromString<List<HistoryItem>>(raw).sortedByDescending { it.updatedAt }
    }.getOrDefault(emptyList())

    private fun persist() {
        prefs.edit().putString(KEY, json.encodeToString(_items.value)).apply()
    }

    fun upsert(item: HistoryItem) {
        val others = _items.value.filterNot { it.key == item.key }
        _items.value = (listOf(item) + others).take(100)
        persist()
    }

    fun find(sourceId: String, vodId: String): HistoryItem? =
        _items.value.find { it.key == "$sourceId:$vodId" }

    fun remove(key: String) {
        _items.value = _items.value.filterNot { it.key == key }
        persist()
    }

    fun clear() {
        _items.value = emptyList()
        persist()
    }

    private companion object {
        const val KEY = "history"
    }
}
