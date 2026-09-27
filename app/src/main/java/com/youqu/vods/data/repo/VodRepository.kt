package com.youqu.vods.data.repo

import com.youqu.vods.data.model.Category
import com.youqu.vods.data.model.PageData
import com.youqu.vods.data.model.VodDetail
import com.youqu.vods.data.model.VodFilter
import com.youqu.vods.data.model.VodSource
import com.youqu.vods.data.local.SourceStore
import com.youqu.vods.data.local.SettingsStore
import com.youqu.vods.data.remote.RemoteSourceApi
import com.youqu.vods.data.remote.VodApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** 统一数据仓库：所有请求按 sourceId 路由到对应数据源 */
class VodRepository(
    private val api: VodApi,
    private val sourceStore: SourceStore,
    private val remoteSourceApi: RemoteSourceApi,
    private val settings: SettingsStore,
) {

    /**
     * 从远程地址同步数据源配置，返回 Pair(新增, 更新)。
     * 失败时抛出异常，由调用方决定是否提示。
     */
    suspend fun syncRemoteSources(url: String = settings.sourcesUrl.value): Pair<Int, Int> {
        val remote = remoteSourceApi.fetch(url)
        if (remote.isEmpty()) throw java.io.IOException("远程数据源列表为空")
        val diff = sourceStore.mergeRemote(remote)
        settings.markSynced()
        return diff
    }
    fun source(id: String): VodSource? = sourceStore.byId(id)

    fun allSources(): List<VodSource> = sourceStore.sources.value

    fun currentSource(): VodSource? = sourceStore.current()

    suspend fun categories(source: VodSource): List<Category> = api.categories(source)

    suspend fun videos(
        source: VodSource,
        typeId: String? = null,
        page: Int = 1,
        filter: VodFilter = VodFilter(),
        pageSize: Int = VodApi.DEFAULT_PAGE_SIZE,
    ): PageData = api.videos(source, typeId, page, filter, pageSize)

    suspend fun detail(source: VodSource, vodId: String): VodDetail =
        api.detail(source, vodId)

    suspend fun search(source: VodSource, wd: String): PageData = api.search(source, wd)

    /**
     * 聚合搜索：并发请求所有启用源，单个源失败不影响其他源，
     * 结果以 (源, 数据或异常) 返回。
     */
    suspend fun aggregateSearch(wd: String): List<SourceResult> = coroutineScope {
        val enabled = sourceStore.sources.value.filter { it.enabled }
        enabled.map { s ->
            async {
                try {
                    SourceResult(s, api.search(s, wd), null)
                } catch (e: Exception) {
                    SourceResult(s, PageData(), e.message ?: e.toString())
                }
            }
        }.awaitAll()
    }

    data class SourceResult(
        val source: VodSource,
        val page: PageData,
        val error: String?,
    )
}
