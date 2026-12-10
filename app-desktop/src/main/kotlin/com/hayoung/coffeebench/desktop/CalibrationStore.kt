package com.hayoung.coffeebench.desktop

import com.hayoung.coffeebench.core.Calibration
import java.awt.GraphicsConfiguration
import java.io.File
import java.util.Properties

/**
 * 창이 놓인 모니터. 같은 모니터라도 해상도나 배율이 바뀌면 px/mm가 달라지므로 키에 포함한다.
 */
data class DisplayInfo(val key: String, val label: String, val fallbackPxPerMm: Double) {
    companion object {
        fun of(gc: GraphicsConfiguration): DisplayInfo {
            val device = gc.device
            val mode = device.displayMode
            val scale = gc.defaultTransform.scaleX
            val screens = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices
            val index = screens.indexOf(device).takeIf { it >= 0 }?.plus(1)
            val percent = Math.round(scale * 100)
            return DisplayInfo(
                key = "${device.iDstring}|${mode.width}x${mode.height}|$percent",
                label = "모니터 ${index ?: "?"} (${mode.width}×${mode.height}, $percent%)",
                // 운영체제는 배율 100%를 96dpi로 가정한다. 실제와 다를 수 있어 보정 전 추정값으로만 쓴다.
                fallbackPxPerMm = 96.0 * scale / 25.4,
            )
        }
    }
}

/** 모니터별 보정값을 사용자 설정 폴더의 properties 파일에 저장한다. */
class CalibrationStore(private val file: File = defaultFile()) {
    private val props = Properties().apply {
        if (file.isFile) file.inputStream().use { load(it) }
    }

    fun load(key: String): Calibration? =
        props.getProperty(key)?.toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }?.let(::Calibration)

    fun save(key: String, calibration: Calibration) {
        props.setProperty(key, calibration.pxPerMm.toString())
        file.parentFile.mkdirs()
        file.outputStream().use { props.store(it, "CoffeeBench screen calibration (px per mm)") }
    }

    companion object {
        fun defaultFile(): File {
            val base = System.getenv("APPDATA")?.let(::File)
                ?: File(System.getProperty("user.home"), ".config")
            return File(base, "CoffeeBench/calibration.properties")
        }
    }
}
