package com.hayoung.coffeebench.mobile

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.hayoung.coffeebench.core.Calibration
import com.hayoung.coffeebench.render2d.BenchScreen

/** 안드로이드 진입점. 터치 조작은 로드맵 5단계에서 다듬는다. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("calibration", Context.MODE_PRIVATE)
        val metrics = resources.displayMetrics
        // 화면을 돌려도 같은 키가 되도록 짧은 변을 앞에 둔다.
        val key = "${minOf(metrics.widthPixels, metrics.heightPixels)}x${maxOf(metrics.widthPixels, metrics.heightPixels)}"

        setContent {
            var calibration by remember {
                mutableStateOf(prefs.getFloat(key, 0f).takeIf { it > 0f }?.let { Calibration(it.toDouble()) })
            }
            BenchScreen(
                calibration = calibration,
                // xdpi는 제조사가 알려준 실제 화면 밀도라 보통 실제와 가깝다.
                fallbackPxPerMm = metrics.xdpi / 25.4,
                displayName = "이 기기",
                onCalibrationChange = {
                    calibration = it
                    prefs.edit().putFloat(key, it.pxPerMm.toFloat()).apply()
                },
            )
        }
    }
}
