package com.youqu.vods

import android.app.Application
import com.youqu.vods.di.AppGraph

class VodsApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
    }
}
