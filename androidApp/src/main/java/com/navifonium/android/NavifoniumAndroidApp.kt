package com.navifonium.android

import android.app.Application
import com.navifonium.shared.state.NavifoniumController

class NavifoniumAndroidApp : Application() {
    lateinit var androidBridge: AndroidPlatformBridge
        private set
    lateinit var controller: NavifoniumController
        private set

    override fun onCreate() {
        super.onCreate()
        androidBridge = AndroidPlatformBridge(this)
        controller = NavifoniumController(androidBridge)
    }
}
