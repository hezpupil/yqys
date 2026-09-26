package com.youqu.vods

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
            YouQuTheme {
                val updateVm: UpdateViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            UpdateViewModel(AppGraph.container.updater, AppGraph.container.settings)
                        }
                    },
                )
                val autoCheck by updateVm.autoCheck.collectAsStateWithLifecycle()
                val updateState by updateVm.state.collectAsStateWithLifecycle()

                // 启动时静默检查一次远程更新
                LaunchedEffect(Unit) {
                    if (autoCheck) updateVm.check(manual = false)
                }

                AppNav(AppGraph.container)

                if (updateState.pendingDialog) {
                    UpdateDialog(updateVm)
                }
            }
        }
    }
}
