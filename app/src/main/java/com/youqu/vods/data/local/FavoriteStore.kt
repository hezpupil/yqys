package com.youqu.vods.data.local

import android.content.Context
import com.youqu.vods.data.model.FavoriteItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 收藏存储 */
class FavoriteStore(context: Context) {

    private val prefs = context.getSharedPreferences("youqu_favorites", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<FavoriteItem>> = _items.asStateFlow()

    private fun load(): List<FavoriteItem> = runCatching {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        json.decodeFromString<List<FavoriteItem>>(raw)
    }.getOrDefault(emptyList())

    private fun persist() {
        prefs.edit().putString(KEY, json.encodeToString(_items.value)).apply()
    }

    fun isFavorite(sourceId: String, vodId: String): Boolean =
        _items.value.any { it.key == "$sourceId:$vodId" }

    fun toggle(sourceId: String, vodId: String, name: String, pic: String, remarks: String): Boolean {
        val key = "$sourceId:$vodId"
        val existing = _items.value.find { it.key == key }
        return if (existing != null) {
            _items.value = _items.value.filterNot { it.key == key }
            persist()
            false
        } else {
            _items.value = listOf(
                FavoriteItem(sourceId, vodId, name, pic, remarks, System.currentTimeMillis()),
            ) + _items.value
            persist()
            true
        }
    }

    private companion object {
        const val KEY = "favorites"
    }
}
