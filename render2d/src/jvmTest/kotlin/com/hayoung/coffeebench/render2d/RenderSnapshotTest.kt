package com.hayoung.coffeebench.render2d

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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

    @Test
    fun setRowHoverAndContextMenu() {
        val out = dir ?: return
        runDesktopComposeUiTest(width = 1200, height = 760) {
            val state = BenchState()
            setContent {
                BenchScreen(
                    state = state, library = Library(DefaultLibrary.items), onLibraryChange = {},
                    calibration = Calibration(4.0), fallbackPxPerMm = 4.0, displayName = "테스트", onCalibrationChange = {},
                )
            }
            waitForIdle()
            runOnIdle {
                state.place(PartSpec("판", Size3.mm(40.0, 25.0, 1.0)), state.viewCenterWorld)
                state.addSetFromSelection("전원부")
                // 숨김 아이콘도 보이도록 숨긴 부품 하나를 둔다.
                state.place(PartSpec("숨긴 판", Size3.mm(20.0, 20.0, 1.0)))
                state.setHidden(state.selection, true)
                state.selection = emptySet()
            }
            onNodeWithText("배치 목록").performClick()
            waitForIdle()
            onNodeWithText("전원부 (1)").performMouseInput { moveTo(center) }
            waitForIdle()
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(out, "set_hover.png"))
            onNodeWithTag(BENCH_CANVAS_TAG).performMouseInput {
                moveTo(center)
                press(androidx.compose.ui.test.MouseButton.Secondary)
                release(androidx.compose.ui.test.MouseButton.Secondary)
            }
            waitForIdle()
            // 메뉴는 별도 팝업(두 번째 루트)이다.
            ImageIO.write(onAllNodes(isRoot())[1].captureToImage().toAwtImage(), "png", File(out, "context_menu.png"))
        }
    }

    @Test
    fun wiringAndChecks() {
        val out = dir ?: return
        runDesktopComposeUiTest(width = BenchScreenSize.MIN_WIDTH_DP, height = 800) {
            val state = BenchState()
            setContent {
                BenchScreen(
                    state = state, library = Library(DefaultLibrary.items), onLibraryChange = {},
                    calibration = Calibration(8.0), fallbackPxPerMm = 8.0, displayName = "테스트", onCalibrationChange = {},
                )
            }
            waitForIdle()
            runOnIdle {
                fun item(id: String) = DefaultLibrary.items.first { it.id == "builtin:$id" }
                val c = state.viewCenterWorld
                state.place(item("breadboard-170").spec, com.hayoung.coffeebench.core.Vec2(c.x - 10, c.y))
                val bb = state.selection.single()
                state.place(item("holder-aa-2").spec, com.hayoung.coffeebench.core.Vec2(c.x - 10, c.y - 40))
                val bat = state.selection.single()
                state.place(item("led-5mm").instantiate(com.hayoung.coffeebench.core.ParamValues(mapOf("color" to "red"))), com.hayoung.coffeebench.core.Vec2(c.x + 40, c.y))
                val led = state.selection.single()
                var l = state.layout
                l = l.connect(com.hayoung.coffeebench.core.PinRef(bat, "+"), com.hayoung.coffeebench.core.PinRef(led, "A"), com.hayoung.coffeebench.core.Medium.Wire(24), com.hayoung.coffeebench.core.Joint.Solder,
                    listOf(com.hayoung.coffeebench.core.Point.mm(c.x + 40, c.y - 40)))!!.first
                l = l.connect(com.hayoung.coffeebench.core.PinRef(led, "K"), com.hayoung.coffeebench.core.PinRef(bat, "-"), com.hayoung.coffeebench.core.Medium.Dupont(200, "mm"))!!.first
                l = l.connect(com.hayoung.coffeebench.core.PinRef(bat, "-"), com.hayoung.coffeebench.core.PinRef(bb, "a1"), com.hayoung.coffeebench.core.Medium.SolidJumper)!!.first
                state.edit(l)
                state.selection = emptySet()
                state.selectConnection(l.connections.first().id)
            }
            onNodeWithText("검사", substring = true).performClick()
            waitForIdle()
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(out, "wiring.png"))
        }
    }
}
