package com.youqu.vods

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.youqu.vods.di.AppGraph
import com.youqu.vods.ui.nav.AppNav
import com.youqu.vods.ui.theme.YouQuTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            YouQuTheme {
                AppNav(AppGraph.container)
            }
        }
    }
}
