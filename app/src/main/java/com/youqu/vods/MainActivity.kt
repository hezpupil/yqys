package com.youqu.vods

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.nav.AppNav
import com.youqu.vods.ui.theme.YouQuTheme
import com.youqu.vods.ui.update.UpdateDialog
import com.youqu.vods.ui.update.UpdateViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings = AppGraph.container.settings
            val themeMode by settings.themeMode.collectAsStateWithLifecycle()
            val darkTheme = when (themeMode) {
                1 -> false
                2 -> true
                else -> isSystemInDarkTheme()
            }
            YouQuTheme(darkTheme = darkTheme) {
                val container = AppGraph.container
                val updateVm: UpdateViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            UpdateViewModel(container.updater, container.settings)
                        }
                    },
                )
                val autoCheck by updateVm.autoCheck.collectAsStateWithLifecycle()
                val autoSync by container.settings.autoSyncSources.collectAsStateWithLifecycle()
                val updateState by updateVm.state.collectAsStateWithLifecycle()

                // 启动时：先同步远程数据源 → 探测各源可用性 → 再静默检查新版本
                LaunchedEffect(Unit) {
                    if (autoSync) {
                        runCatching { container.repo.syncRemoteSources() }
                    }
                    runCatching { container.sourceHealth.checkAll(container.sourceStore.sources.value) }
                    if (autoCheck) updateVm.check(manual = false)
                }

                AppNav(container)

                if (updateState.pendingDialog) {
                    UpdateDialog(updateVm)
                }
            }
        }
    }
}
