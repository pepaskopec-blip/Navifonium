package com.navifonium.shared.platform

actual fun currentTimeMillis(): Long = System.currentTimeMillis()
actual fun platformName(): String = "Android (Media3 + 64-bit DSP + Android Auto)"
actual fun isAndroidPlatform(): Boolean = true
