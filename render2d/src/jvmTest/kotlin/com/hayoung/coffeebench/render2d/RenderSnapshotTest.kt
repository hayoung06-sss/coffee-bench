package com.hayoung.coffeebench.render2d

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.hayoung.coffeebench.core.Calibration
import com.hayoung.coffeebench.core.DefaultLibrary
import com.hayoung.coffeebench.core.Library
import com.hayoung.coffeebench.core.PartSpec
import com.hayoung.coffeebench.core.Size3
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/**
 * 눈으로 확인할 화면 캡처를 남긴다. 시스템 속성 `snapshot.dir`가 가리키는 폴더가 있을 때만 쓴다.
 * 예: ./gradlew :render2d:jvmTest -Dsnapshot.dir=... (jvmTest 태스크에 전달되도록 설정 필요)
 * 또는 환경 변수 COFFEEBENCH_SNAPSHOT_DIR.
 */
@OptIn(ExperimentalTestApi::class)
class RenderSnapshotTest {
    private val dir: File? = (System.getProperty("snapshot.dir") ?: System.getenv("COFFEEBENCH_SNAPSHOT_DIR"))
        ?.let(::File)?.takeIf { it.isDirectory }

    @Test
    fun tagChipHover() {
        val out = dir ?: return
        runDesktopComposeUiTest(width = 600, height = 500) {
            setContent {
                BenchScreen(
                    state = BenchState(), library = Library(DefaultLibrary.items), onLibraryChange = {},
                    calibration = Calibration(4.0), fallbackPxPerMm = 4.0, displayName = "테스트", onCalibrationChange = {},
                )
            }
            onAllNodesWithText("ESP32").onFirst().performMouseInput { moveTo(center) }
            waitForIdle()
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(out, "chip_hover.png"))
        }
    }

    @Test
    fun canvasDoesNotDrawOverPanels() {
        val out = dir ?: return
        runDesktopComposeUiTest(width = 1400, height = 850) {
            val state = BenchState()
            setContent {
                BenchScreen(
                    state = state, library = Library(DefaultLibrary.items), onLibraryChange = {},
                    calibration = Calibration(4.0), fallbackPxPerMm = 4.0, displayName = "테스트", onCalibrationChange = {},
                )
            }
            waitForIdle()
            runOnIdle {
                // 캔버스 왼쪽·오른쪽·위쪽 가장자리에 걸치게 큰 부품을 놓는다.
                val w = state.viewSize.width
                state.place(PartSpec("왼쪽", Size3.mm(80.0, 30.0, 1.0)), state.toWorld(Offset(0f, 300f)))
                state.place(PartSpec("오른쪽", Size3.mm(80.0, 30.0, 1.0)), state.toWorld(Offset(w, 400f)))
                state.place(PartSpec("위쪽", Size3.mm(60.0, 40.0, 1.0)), state.toWorld(Offset(w / 2, 0f)))
                state.pan = state.pan + Offset(-13f, -7f)
            }
            waitForIdle()
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(out, "bench_clip.png"))
        }
    }

    @Test
    fun toolbarAtMinimumWidth() {
        val out = dir ?: return
        for (w in listOf(BenchScreenSize.MIN_WIDTH_DP)) {
            runDesktopComposeUiTest(width = w, height = BenchScreenSize.MIN_HEIGHT_DP) {
                setContent {
                    BenchScreen(
                        state = BenchState(), library = Library(DefaultLibrary.items), onLibraryChange = {},
                        calibration = Calibration(4.0), fallbackPxPerMm = 4.0, displayName = "테스트", onCalibrationChange = {},
                    )
                }
                waitForIdle()
                ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(out, "toolbar_$w.png"))
            }
        }
    }
}
