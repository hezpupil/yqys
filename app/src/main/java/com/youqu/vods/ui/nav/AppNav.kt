package com.youqu.vods.ui.nav

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.youqu.vods.di.AppContainer
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.detail.DetailScreen
import com.youqu.vods.ui.home.HomeScreen
import com.youqu.vods.ui.library.FavoritesScreen
import com.youqu.vods.ui.library.HistoryScreen
import com.youqu.vods.ui.mine.MineScreen
import com.youqu.vods.ui.player.PlayerScreen
import com.youqu.vods.ui.search.SearchScreen
import com.youqu.vods.ui.source.SourceScreen
import com.youqu.vods.ui.update.UpdateScreen

object Routes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val MINE = "mine"
    const val FAVORITES = "favorites"
    const val HISTORY = "history"
    const val SOURCES = "sources"
    const val UPDATE = "update"
    const val DETAIL = "detail/{sourceId}/{vodId}"
    const val PLAYER = "player/{sourceId}/{vodId}/{groupIndex}/{episodeIndex}"
}

@Composable
fun AppNav(container: AppContainer = AppGraph.container) {
    val nav = rememberNavController()

    fun openDetail(sourceId: String, vodId: String) {
        nav.navigate("detail/$sourceId/$vodId")
    }

    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onOpenSearch = { nav.navigate(Routes.SEARCH) },
                onOpenMine = { nav.navigate(Routes.MINE) },
                onOpenDetail = { s, v -> openDetail(s, v) },
                onOpenSources = { nav.navigate(Routes.SOURCES) },
            )
        }
        composable(Routes.SEARCH) {
            SearchScreen(
                onBack = { nav.popBackStack() },
                onOpenDetail = { s, v -> openDetail(s, v) },
            )
        }
        composable(Routes.MINE) {
            MineScreen(
                onOpenFavorites = { nav.navigate(Routes.FAVORITES) },
                onOpenHistory = { nav.navigate(Routes.HISTORY) },
                onOpenSources = { nav.navigate(Routes.SOURCES) },
                onOpenUpdate = { nav.navigate(Routes.UPDATE) },
            )
        }
        composable(Routes.FAVORITES) {
            FavoritesScreen(onBack = { nav.popBackStack() }, onOpenDetail = { s, v -> openDetail(s, v) })
        }
        composable(Routes.HISTORY) {
            HistoryScreen(onBack = { nav.popBackStack() }, onOpenDetail = { s, v -> openDetail(s, v) })
        }
        composable(Routes.SOURCES) {
            SourceScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.UPDATE) {
            UpdateScreen(onBack = { nav.popBackStack() })
        }
        composable(
            Routes.DETAIL,
            arguments = listOf(
                navArgument("sourceId") { type = NavType.StringType },
                navArgument("vodId") { type = NavType.StringType },
            ),
        ) { entry ->
            val sid = entry.arguments?.getString("sourceId").orEmpty()
            val vid = entry.arguments?.getString("vodId").orEmpty()
            DetailScreen(
                sourceId = sid,
                vodId = vid,
                onBack = { nav.popBackStack() },
                onPlay = { g, e -> nav.navigate("player/$sid/$vid/$g/$e") },
            )
        }
        composable(
            Routes.PLAYER,
            arguments = listOf(
                navArgument("sourceId") { type = NavType.StringType },
                navArgument("vodId") { type = NavType.StringType },
                navArgument("groupIndex") { type = NavType.IntType },
                navArgument("episodeIndex") { type = NavType.IntType },
            ),
        ) { entry ->
            val sid = entry.arguments?.getString("sourceId").orEmpty()
            val vid = entry.arguments?.getString("vodId").orEmpty()
            val g = entry.arguments?.getInt("groupIndex") ?: 0
            val e = entry.arguments?.getInt("episodeIndex") ?: 0
            PlayerScreen(
                sourceId = sid,
                vodId = vid,
                startGroup = g,
                startEpisode = e,
                onBack = { nav.popBackStack() },
            )
        }
    }
}
