package com.youqu.vods.ui.nav

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.youqu.vods.di.AppContainer
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.detail.DetailScreen
import com.youqu.vods.ui.home.HomeScreen
import com.youqu.vods.ui.library.FavoritesScreen
import com.youqu.vods.ui.library.HistoryScreen
import com.youqu.vods.ui.list.ListScreen
import com.youqu.vods.ui.player.PlayerScreen
import com.youqu.vods.ui.search.SearchScreen
import com.youqu.vods.ui.settings.SettingsScreen
import com.youqu.vods.ui.settings.SourceSelectScreen
import com.youqu.vods.ui.update.UpdateScreen

object Routes {
    const val HOME = "home"
    const val LIST = "list"
    const val SETTINGS = "settings"
    const val SOURCE_SELECT = "source_select"
    const val SEARCH = "search"
    const val FAVORITES = "favorites"
    const val HISTORY = "history"
    const val UPDATE = "update"
    const val DETAIL = "detail/{sourceId}/{vodId}"
    const val PLAYER = "player/{sourceId}/{vodId}/{groupIndex}/{episodeIndex}"
}

private data class TabItem(
    val route: String,
    val label: String,
    val filled: ImageVector,
    val outlined: ImageVector,
)

private val TABS = listOf(
    TabItem(Routes.HOME, "首页", Icons.Filled.Home, Icons.Outlined.Home),
    TabItem(Routes.LIST, "列表", Icons.Filled.List, Icons.Outlined.List),
    TabItem(Routes.SETTINGS, "设置", Icons.Filled.Settings, Icons.Outlined.Settings),
)

@Composable
fun AppNav(container: AppContainer = AppGraph.container) {
    val nav = rememberNavController()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = TABS.any { it.route == currentRoute }

    // 首页分区「更多」→ 列表页并预选该分类
    var pendingTypeId by remember { mutableStateOf<String?>(null) }

    fun openDetail(sourceId: String, vodId: String) {
        nav.navigate("detail/$sourceId/$vodId")
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                AppBottomBar(
                    currentRoute = currentRoute,
                    onSelect = { route ->
                        nav.navigate(route) {
                            popUpTo(Routes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding),
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onOpenSearch = { nav.navigate(Routes.SEARCH) },
                    onOpenDetail = { s, v -> openDetail(s, v) },
                    onOpenCategory = { typeId ->
                        pendingTypeId = typeId
                        nav.navigate(Routes.LIST) {
                            popUpTo(Routes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                    onOpenUpdate = { nav.navigate(Routes.UPDATE) },
                )
            }
            composable(Routes.LIST) {
                ListScreen(
                    onOpenDetail = { s, v -> openDetail(s, v) },
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                    pendingTypeId = pendingTypeId,
                    onConsumePending = { pendingTypeId = null },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onOpenSourceSelect = { nav.navigate(Routes.SOURCE_SELECT) },
                    onOpenFavorites = { nav.navigate(Routes.FAVORITES) },
                    onOpenHistory = { nav.navigate(Routes.HISTORY) },
                    onOpenUpdate = { nav.navigate(Routes.UPDATE) },
                )
            }
            composable(Routes.SOURCE_SELECT) {
                SourceSelectScreen(onBack = { nav.popBackStack() })
            }
            composable(Routes.SEARCH) {
                SearchScreen(
                    onBack = { nav.popBackStack() },
                    onOpenDetail = { s, v -> openDetail(s, v) },
                )
            }
            composable(Routes.FAVORITES) {
                FavoritesScreen(onBack = { nav.popBackStack() }, onOpenDetail = { s, v -> openDetail(s, v) })
            }
            composable(Routes.HISTORY) {
                HistoryScreen(
                    onBack = { nav.popBackStack() },
                    onOpenDetail = { s, v -> openDetail(s, v) },
                    onResume = { s, v, g, e -> nav.navigate("player/$s/$v/$g/$e") },
                )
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
}

@Composable
private fun AppBottomBar(currentRoute: String?, onSelect: (String) -> Unit) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 3.dp,
    ) {
        TABS.forEach { tab ->
            val selected = currentRoute == tab.route
            NavigationBarItem(
                selected = selected,
                onClick = { onSelect(tab.route) },
                icon = {
                    Icon(
                        imageVector = if (selected) tab.filled else tab.outlined,
                        contentDescription = tab.label,
                    )
                },
                label = {
                    Text(tab.label, style = MaterialTheme.typography.labelMedium)
                },
                alwaysShowLabel = true,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}
