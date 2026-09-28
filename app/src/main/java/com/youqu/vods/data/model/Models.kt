package com.youqu.vods.data.model

import kotlinx.serialization.Serializable

/** 一个资源站数据源配置；remote=true 表示由远程 sources.json 下发 */
@Serializable
data class VodSource(
    val id: String,
    val name: String,
    val api: String,
    val enabled: Boolean = true,
    val remote: Boolean = false,
    /** 远程源的唯一键（服务端 id 或接口地址），用于增量合并去重 */
    val remoteKey: String = "",
)

/** 列表条目（封面卡片） */
data class VodItem(
    val sourceId: String,
    val vodId: String,
    val name: String,
    val pic: String,
    val remarks: String,
    val typeName: String = "",
    val year: String = "",
    val area: String = "",
    /** 更新时间（yyyy-MM-dd HH:mm:ss），用于「最新」排序 */
    val time: String = "",
) {
    val yearInt: Int get() = year.trim().take(4).toIntOrNull() ?: 0
}

/** 分类 */
data class Category(
    val typeId: String,
    val typeName: String,
    val parentId: String = "",
) {
    /** 是否一级分类（type_pid 为空或 0） */
    val isTop: Boolean get() = parentId.isBlank() || parentId == "0"
}

/** 列表页筛选条件（年份 / 地区 / 时间排序） */
data class VodFilter(
    val year: String = "",
    val area: String = "",
    val newestFirst: Boolean = true,
) {
    val active: Boolean get() = year.isNotBlank() || area.isNotBlank() || !newestFirst
}

/** 单集 */
data class Episode(
    val name: String,
    val url: String,
)

/** 一组播放线路（vod_play_from 对应的一组集数） */
data class PlayGroup(
    val from: String,
    val episodes: List<Episode>,
)

/** 详情页数据 */
data class VodDetail(
    val sourceId: String,
    val vodId: String,
    val name: String,
    val pic: String,
    val typeName: String,
    val year: String,
    val area: String,
    val remarks: String,
    val content: String,
    val groups: List<PlayGroup>,
)

/** 分页数据 */
data class PageData(
    val page: Int = 1,
    val pageCount: Int = 1,
    val items: List<VodItem> = emptyList(),
)

/** 观看历史 */
@Serializable
data class HistoryItem(
    val sourceId: String,
    val vodId: String,
    val name: String,
    val pic: String,
    val remarks: String,
    val groupIndex: Int,
    val episodeIndex: Int,
    val episodeName: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
) {
    val key: String get() = "$sourceId:$vodId"
}

/** 收藏 */
@Serializable
data class FavoriteItem(
    val sourceId: String,
    val vodId: String,
    val name: String,
    val pic: String,
    val remarks: String,
    val updatedAt: Long,
) {
    val key: String get() = "$sourceId:$vodId"
}
