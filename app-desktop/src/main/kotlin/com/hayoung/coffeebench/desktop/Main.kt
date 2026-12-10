package com.hayoung.coffeebench.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.hayoung.coffeebench.render2d.BenchScreen
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.beans.PropertyChangeListener

fun main() = application {
    val store = remember { CalibrationStore() }
    Window(
        onCloseRequest = ::exitApplication,
        title = "CoffeeBench",
        state = rememberWindowState(width = 1280.dp, height = 800.dp),
    ) {
        var display by remember { mutableStateOf(DisplayInfo.of(window.graphicsConfiguration)) }

        // 창을 다른 모니터로 옮기거나 배율이 바뀌면 그 모니터의 보정값으로 바꾼다.
        DisposableEffect(window) {
            val refresh = { display = DisplayInfo.of(window.graphicsConfiguration) }
            val moved = object : ComponentAdapter() {
                override fun componentMoved(e: ComponentEvent) = refresh()
                override fun componentResized(e: ComponentEvent) = refresh()
            }
            val gcChanged = PropertyChangeListener { refresh() }
            window.addComponentListener(moved)
            window.addPropertyChangeListener("graphicsConfiguration", gcChanged)
            onDispose {
                window.removeComponentListener(moved)
                window.removePropertyChangeListener("graphicsConfiguration", gcChanged)
            }
        }

        var calibration by remember(display.key) { mutableStateOf(store.load(display.key)) }
        BenchScreen(
            calibration = calibration,
            fallbackPxPerMm = display.fallbackPxPerMm,
            displayName = display.label,
            onCalibrationChange = {
                calibration = it
                store.save(display.key, it)
            },
        )
    }
}
