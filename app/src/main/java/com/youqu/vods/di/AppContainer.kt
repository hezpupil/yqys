package com.youqu.vods.di

import android.content.Context
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.youqu.vods.data.local.FavoriteStore
import com.youqu.vods.data.local.HistoryStore
import com.youqu.vods.data.local.SettingsStore
import com.youqu.vods.data.local.SourceStore
import com.youqu.vods.data.remote.VodApi
import com.youqu.vods.data.remote.RemoteSourceApi
import com.youqu.vods.data.repo.SourceHealth
import com.youqu.vods.data.repo.VodRepository
import com.youqu.vods.data.update.AppUpdater
import com.youqu.vods.util.ImageHttp
import okhttp3.OkHttpClient

/** 全局依赖图，Application 启动时初始化 */
object AppGraph {
    lateinit var container: AppContainer
        private set

    fun init(context: Context) {
        container = AppContainer(context)
    }
}

/** 手写依赖容器（不用 Hilt，降低 AGP 9 下的构建风险） */
class AppContainer(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val okHttp = OkHttpClient()
    val api = VodApi(okHttp)
    val remoteSourceApi = RemoteSourceApi(okHttp)
    val sourceStore = SourceStore(context)
    val favoriteStore = FavoriteStore(context)
    val historyStore = HistoryStore(context)
    val settings = SettingsStore(context)
    val updater = AppUpdater(context, okHttp)
    val repo = VodRepository(api, sourceStore, remoteSourceApi, settings)
    val sourceHealth = SourceHealth(api, context).apply {
        onNetworkChange = {
            repo.clearCategoryCache()
            scope.launch { checkAll(sourceStore.sources.value, force = true) }
        }
    }

    /** 图片加载器：使用带防盗链 Referer/UA + 协议互换重试的专用客户端 */
    val imageLoader: ImageLoader = ImageLoader.Builder(context)
        .components {
            add(OkHttpNetworkFetcherFactory(callFactory = ImageHttp.client))
        }
        .build()
}
