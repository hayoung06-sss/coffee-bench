package com.hayoung.coffeebench.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.hayoung.coffeebench.render2d.BenchScreen

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "CoffeeBench") {
        BenchScreen()
    }
}
