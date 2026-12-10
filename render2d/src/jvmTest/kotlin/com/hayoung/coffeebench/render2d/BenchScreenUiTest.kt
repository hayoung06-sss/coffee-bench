package com.hayoung.coffeebench.render2d

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import kotlin.test.assertNull
import com.hayoung.coffeebench.core.pinWorld
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.hayoung.coffeebench.core.Calibration
import com.hayoung.coffeebench.core.DefaultLibrary
import com.hayoung.coffeebench.core.Length
import com.hayoung.coffeebench.core.Library
import com.hayoung.coffeebench.core.PartSpec
import com.hayoung.coffeebench.core.Size3
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** 마우스 없이 화면 동작을 확인한다. */
@OptIn(ExperimentalTestApi::class)
class BenchScreenUiTest {
    private fun content(state: BenchState, onLibrary: (Library) -> Unit = {}) = @androidx.compose.runtime.Composable {
        var library by androidx.compose.runtime.remember { mutableStateOf(Library(DefaultLibrary.items)) }
        BenchScreen(
            state = state,
            library = library,
            onLibraryChange = { library = it; onLibrary(it) },
            calibration = Calibration(4.0),
            fallbackPxPerMm = 4.0,
            displayName = "테스트",
            onCalibrationChange = {},
        )
    }

    @Test
    fun addButtonPlacesAndSelectsPart() = runComposeUiTest {
        val state = BenchState()
        var lastLibrary: Library? = null
        setContent(content(state) { lastLibrary = it })
        onAllNodesWithText("추가").onFirst().performClick()
        waitForIdle()
        assertEquals(1, state.layout.parts.size)
        assertEquals(setOf(state.layout.parts.single().id), state.selection)
        // 최근 사용 시각이 기록된다.
        assertNotNull(lastLibrary!!.items.first { it.spec.name == state.layout.parts.single().name }.lastUsed)
        // 인스펙터에 이름이 보인다.
        onNodeWithText("인스펙터").assertExists()
    }

    @Test
    fun inspectorXCommitsOnEnterAsOneUndoStep() = runComposeUiTest {
        val state = BenchState()
        setContent(content(state))
        runOnIdle { state.place(PartSpec("판", Size3.mm(20.0, 10.0, 1.0))) }
        waitForIdle()
        val x = onNode(hasSetTextAction() and hasText("X (mm)", substring = true))
        x.performTextReplacement("12.5")
        x.performImeAction()
        waitForIdle()
        assertEquals(Length.mm(12.5), state.layout.parts.single().topLeft().x)
        runOnIdle { state.undo() }
        waitForIdle()
        assertTrue(state.layout.parts.single().topLeft().x != Length.mm(12.5))
    }

    @Test
    fun invalidInspectorInputIsNotApplied() = runComposeUiTest {
        val state = BenchState()
        setContent(content(state))
        runOnIdle { state.place(PartSpec("판", Size3.mm(20.0, 10.0, 1.0))) }
        waitForIdle()
        val before = state.layout
        val w = onNode(hasSetTextAction() and hasText("가로", substring = true))
        w.performTextReplacement("abc")
        w.performImeAction()
        waitForIdle()
        assertEquals(before, state.layout)
    }

    @Test
    fun groupButtonGroupsSelection() = runComposeUiTest {
        val state = BenchState()
        setContent(content(state))
        runOnIdle {
            state.place(PartSpec("a", Size3.mm(10.0, 10.0, 1.0)))
            state.place(PartSpec("b", Size3.mm(10.0, 10.0, 1.0)), com.hayoung.coffeebench.core.Vec2(50.0, 50.0))
            state.selectAll()
        }
        waitForIdle()
        onAllNodesWithText("묶기").onFirst().performClick()
        waitForIdle()
        assertEquals(1, state.layout.groups.size)
        assertTrue(state.layout.parts.all { it.group == state.layout.groups.single().id })
    }

    @Test
    fun ledStripAsksCountThenPlaces() = runComposeUiTest {
        val state = BenchState()
        setContent(content(state))
        // 60/m 스트립 행의 「추가」: 검색으로 좁힌 뒤 누른다.
        onNode(hasSetTextAction() and hasText("검색", substring = true)).performTextReplacement("60/m")
        waitForIdle()
        onAllNodesWithText("추가").onFirst().performClick()
        waitForIdle()
        val count = onNode(hasSetTextAction() and hasText("LED 개수", substring = true))
        count.performTextReplacement("30")
        onNodeWithText("놓기").performClick()
        waitForIdle()
        val p = state.layout.parts.single()
        assertEquals(Length.mm(500.1), p.size.w)
        assertTrue(p.name.endsWith("30개"))
    }

    @Test
    fun ledColorChosenInDialogAndReappliedInInspector() = runComposeUiTest {
        val state = BenchState()
        setContent(content(state))
        onNode(hasSetTextAction() and hasText("검색", substring = true)).performTextReplacement("LED 5mm")
        waitForIdle()
        onAllNodesWithText("추가").onFirst().performClick()
        waitForIdle()
        onNodeWithText("빨강 ▾").performClick()
        waitForIdle()
        onNodeWithText("파랑").performClick()
        onNodeWithText("놓기").performClick()
        waitForIdle()
        val p = state.layout.parts.single()
        assertEquals("LED 5mm 파랑", p.name)
        assertEquals("3", p.spec.props[com.hayoung.coffeebench.core.Props.LED_VF])
        // 인스펙터의 「규격」에서 초록으로 다시 고른다.
        onNodeWithText("파랑 ▾").performClick()
        waitForIdle()
        onNodeWithText("초록").performClick()
        onNodeWithText("규격 적용").performClick()
        waitForIdle()
        assertEquals("LED 5mm 초록", state.layout.parts.single().name)
        assertEquals(p.topLeft(), state.layout.parts.single().topLeft())
    }

    @Test
    fun rightClickOpensMenuAndDeletes() = runComposeUiTest {
        val state = BenchState()
        setContent(content(state))
        waitForIdle()
        runOnIdle { state.place(PartSpec("판", Size3.mm(30.0, 20.0, 1.0)), state.viewCenterWorld); state.selection = emptySet() }
        waitForIdle()
        onNodeWithTag(BENCH_CANVAS_TAG).performMouseInput {
            moveTo(center)
            press(MouseButton.Secondary)
            release(MouseButton.Secondary)
        }
        waitForIdle()
        assertEquals(1, state.selection.size, "우클릭한 부품이 선택된다")
        onNodeWithText("접착 지정 (4단계)").assertIsNotEnabled()
        onNode(hasText("삭제") and hasText("Delete")).performClick()
        waitForIdle()
        assertTrue(state.layout.parts.isEmpty())
        assertNull(state.contextMenuAt)
    }

    @Test
    fun rightDragPansWithoutMenu() = runComposeUiTest {
        val state = BenchState()
        setContent(content(state))
        waitForIdle()
        runOnIdle { state.place(PartSpec("판", Size3.mm(30.0, 20.0, 1.0)), state.viewCenterWorld) }
        waitForIdle()
        val before = state.pan
        onNodeWithTag(BENCH_CANVAS_TAG).performMouseInput {
            moveTo(center)
            press(MouseButton.Secondary)
            moveBy(androidx.compose.ui.geometry.Offset(60f, 20f))
            release(MouseButton.Secondary)
        }
        waitForIdle()
        assertEquals(before + androidx.compose.ui.geometry.Offset(60f, 20f), state.pan)
        assertNull(state.contextMenuAt)
    }

    @Test
    fun undoRedoButtonsHiddenOnDesktop() = runComposeUiTest {
        setContent(content(BenchState()))
        onAllNodesWithText("실행 취소").assertCountEquals(0)
        onAllNodesWithText("다시 실행").assertCountEquals(0)
    }

    @Test
    fun connectToolDrawsWireAndCheckFindsShort() = runComposeUiTest {
        val state = BenchState()
        setContent(content(state))
        waitForIdle()
        val holder = DefaultLibrary.items.first { it.id == "builtin:holder-aa-2" }
        runOnIdle {
            state.place(holder.spec, state.viewCenterWorld)
            state.switchTool(Tool.Connect)
        }
        waitForIdle()
        val part = state.layout.parts.single()
        fun screenOf(pin: String) = state.toScreen(state.layout.pinWorld(com.hayoung.coffeebench.core.PinRef(part.id, pin))!!)
        val plus = screenOf("+")
        val minus = screenOf("-")
        onNodeWithTag(BENCH_CANVAS_TAG).performMouseInput {
            click(plus)
            // 빈 곳 클릭은 꺾임점
            click(androidx.compose.ui.geometry.Offset((plus.x + minus.x) / 2, plus.y - 60f))
            click(minus)
        }
        waitForIdle()
        val c = state.layout.connections.single()
        assertEquals(1, c.waypoints.size)
        assertEquals(1, state.analysis.errorCount, "+와 −를 이으면 단락")
        onNodeWithText("검사 1").assertExists()
    }
}
