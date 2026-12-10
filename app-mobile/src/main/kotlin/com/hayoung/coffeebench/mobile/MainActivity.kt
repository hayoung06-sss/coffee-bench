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
import com.hayoung.coffeebench.core.DefaultLibrary
import com.hayoung.coffeebench.core.Library
import com.hayoung.coffeebench.render2d.BenchScreen
import com.hayoung.coffeebench.render2d.BenchState

/**
 * 안드로이드 진입점. 터치 조작·하단 시트 인스펙터·파일 열기는 로드맵 5단계에서 한다.
 * 지금은 기본 라이브러리만 쓰고 개인 라이브러리·배치는 저장하지 않는다.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("calibration", Context.MODE_PRIVATE)
        val metrics = resources.displayMetrics
        // 화면을 돌려도 같은 키가 되도록 짧은 변을 앞에 둔다.
        val key = "${minOf(metrics.widthPixels, metrics.heightPixels)}x${maxOf(metrics.widthPixels, metrics.heightPixels)}"

        setContent {
            val state = remember { BenchState() }
            var library by remember { mutableStateOf(Library(DefaultLibrary.items)) }
            var calibration by remember {
                mutableStateOf(prefs.getFloat(key, 0f).takeIf { it > 0f }?.let { Calibration(it.toDouble()) })
            }
            BenchScreen(
                state = state,
                library = library,
                onLibraryChange = { library = it },
                calibration = calibration,
                // xdpi는 제조사가 알려준 실제 화면 밀도라 보통 실제와 가깝다.
                fallbackPxPerMm = metrics.xdpi / 25.4,
                displayName = "이 기기",
                onCalibrationChange = {
                    calibration = it
                    prefs.edit().putFloat(key, it.pxPerMm.toFloat()).apply()
                },
                // 휴대폰에는 Ctrl+Z 같은 단축키가 없으므로 버튼으로 둔다.
                showUndoRedoButtons = true,
            )
        }
    }
}
