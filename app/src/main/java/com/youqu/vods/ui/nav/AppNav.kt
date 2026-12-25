package com.youqu.vods.ui.nav

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.youqu.vods.ui.theme.AppTokens
import com.youqu.vods.ui.theme.LocalAppDark
import com.youqu.vods.ui.theme.appBackgroundBrush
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

    // 系统栏图标深浅：随主题变化，且播放页（深色视频/窗口背景）强制浅色图标
    val themeMode by container.settings.themeMode.collectAsStateWithLifecycle()
    val darkTheme = when (themeMode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val activity = LocalContext.current as? Activity
    LaunchedEffect(currentRoute, darkTheme) {
        val window = activity?.window ?: return@LaunchedEffect
        val insets = WindowCompat.getInsetsController(window, window.decorView)
        val lightBackground = currentRoute != Routes.PLAYER && !darkTheme
        insets.isAppearanceLightStatusBars = lightBackground
        insets.isAppearanceLightNavigationBars = lightBackground
    }

    // 首页分区「更多」→ 列表页并预选该分类
    var pendingTypeId by remember { mutableStateOf<String?>(null) }

    fun openDetail(sourceId: String, vodId: String) {
        nav.navigate("detail/$sourceId/$vodId")
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(appBackgroundBrush()),
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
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
}

/** 玻璃底栏：半透明背景 + 顶部细线 + 绿色激活态（MoonTV MobileBottomNav） */
@Composable
private fun AppBottomBar(currentRoute: String?, onSelect: (String) -> Unit) {
    val dark = LocalAppDark.current
    val glass = if (dark) AppTokens.GlassDark else AppTokens.GlassLight
    val hairline = if (dark) AppTokens.HairlineDark else AppTokens.HairlineLight
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .drawBehind {
                drawLine(
                    color = hairline,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .background(glass)
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TABS.forEach { tab ->
            val selected = currentRoute == tab.route
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clickable(onClick = { onSelect(tab.route) }),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (selected) tab.filled else tab.outlined,
                        contentDescription = tab.label,
                        tint = if (selected) active else inactive,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) active else inactive,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}
