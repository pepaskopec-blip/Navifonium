package com.navifonium.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.navifonium.shared.state.NavifoniumController
import com.navifonium.shared.ui.NavifoniumRoot
import com.navifonium.shared.ui.components.TextInputFocusTracker
import org.jetbrains.skia.Image as SkiaImage
import java.awt.Taskbar
import javax.imageio.ImageIO

private fun loadWindowIconPainter(): BitmapPainter? = runCatching {
    val bytes = DesktopPlatformBridge::class.java.getResourceAsStream("/icons/navifonium.png")?.use { it.readBytes() }
        ?: return@runCatching null
    BitmapPainter(SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap())
}.getOrNull()

private fun applyDesktopTaskbarIcon() {
    runCatching {
        if (!Taskbar.isTaskbarSupported()) return
        val taskbar = Taskbar.getTaskbar()
        if (!taskbar.isSupported(Taskbar.Feature.ICON_IMAGE)) return
        val isMac = System.getProperty("os.name").orEmpty().contains("mac", ignoreCase = true)
        val resourcePath = if (isMac) "/icons/navifonium-dock.png" else "/icons/navifonium.png"
        val awtImage = DesktopPlatformBridge::class.java.getResourceAsStream(resourcePath)?.use { ImageIO.read(it) }
            ?: return
        taskbar.iconImage = awtImage
    }
}

fun main() {
    System.setProperty("apple.awt.application.name", "Navifonium")
    applyDesktopTaskbarIcon()

    application {
        val bridge = remember { DesktopPlatformBridge() }
        val controller = remember { NavifoniumController(bridge) }
        val windowIcon = remember { loadWindowIconPainter() }

        Window(
            onCloseRequest = {
                bridge.stop()
                exitApplication()
            },
            title = "Navifonium — Multiplatform Navidrome & 64-bit DSP Client",
            icon = windowIcon,
            state = rememberWindowState(width = 1220.dp, height = 820.dp),
            onKeyEvent = { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when {
                        event.key == Key.Spacebar && !event.isCtrlPressed && !event.isMetaPressed && !TextInputFocusTracker.isAnyTextInputFocused -> {
                            controller.togglePlayPause()
                            true
                        }
                        event.key == Key.DirectionRight && (event.isMetaPressed || event.isCtrlPressed) -> {
                            controller.nextTrack()
                            true
                        }
                        event.key == Key.DirectionLeft && (event.isMetaPressed || event.isCtrlPressed) -> {
                            controller.previousTrack()
                            true
                        }
                        else -> false
                    }
                } else false
            }
        ) {
            NavifoniumRoot(controller = controller)
        }
    }
}
