package com.navifonium.shared.platform

actual fun currentTimeMillis(): Long = System.currentTimeMillis()
actual fun platformName(): String {
    val os = System.getProperty("os.name") ?: "Desktop"
    return "Desktop JVM ($os • 64-bit DSP)"
}
actual fun isAndroidPlatform(): Boolean = false
