package com.navifonium.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.navifonium.shared.state.NavifoniumController
import com.navifonium.shared.ui.NavifoniumRoot
import com.navifonium.shared.ui.components.TextInputFocusTracker

fun main() = application {
    val bridge = remember { DesktopPlatformBridge() }
    val controller = remember { NavifoniumController(bridge) }

    Window(
        onCloseRequest = {
            bridge.stop()
            exitApplication()
        },
        title = "Navifonium — Multiplatform Navidrome & 64-bit DSP Client",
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
