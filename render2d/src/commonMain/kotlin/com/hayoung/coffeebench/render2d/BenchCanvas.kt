package com.hayoung.coffeebench.render2d

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.Size
import com.hayoung.coffeebench.core.Angle
import com.hayoung.coffeebench.core.Part
import com.hayoung.coffeebench.core.Point
import com.hayoung.coffeebench.core.Vec2
import com.hayoung.coffeebench.core.vec
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow

private sealed interface Gesture {
    data object None : Gesture
    data class Pan(val startPointer: Offset, val startPan: Offset) : Gesture
    /** [grab] = 부품 중심 − 누른 지점(mm). */
    data class Move(val part: Part, val grab: Vec2) : Gesture
    data class Rotate(val part: Part, val startPointerAngle: Double) : Gesture
}

/**
 * 위에서 본 작업대. 격자, 부품, 선택·회전 핸들을 그리고 마우스 조작을 처리한다.
 *
 * - 빈 곳 드래그 또는 가운데·오른쪽 버튼 드래그: 화면 이동
 * - 부품 드래그: 이동(격자 스냅, Alt로 끄기)
 * - 회전 핸들 드래그: 회전(15° 스냅, Alt로 끄기)
 * - 휠: 커서 위치 기준 확대·축소
 */
@Composable
fun BenchCanvas(state: BenchState, onFocusRequest: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val textMeasurer = rememberTextMeasurer()
    val palette = CanvasPalette(
        background = colors.surface,
        gridMinor = colors.outlineVariant.copy(alpha = 0.35f),
        gridMajor = colors.outlineVariant,
        axis = colors.outline,
        partFill = colors.primaryContainer.copy(alpha = 0.55f),
        partStroke = colors.onPrimaryContainer,
        selection = colors.primary,
        overlap = Color(0xFFD32F2F),
        text = colors.onSurface,
    )

    Canvas(
        modifier
            .onSizeChanged { state.viewSize = Size(it.width.toFloat(), it.height.toFloat()) }
            .pointerInput(state) { handlePointer(state, onFocusRequest) },
    ) {
        drawRect(palette.background)
        drawGrid(state, palette)
        val overlapping = state.layout.overlappingIds()
        for (part in state.layout.parts) {
            drawPart(state, part, palette, overlap = part.id in overlapping, selected = part.id == state.selected)
            val label = textMeasurer.measure(part.name, TextStyle(fontSize = 11.sp, color = palette.text))
            val c = state.toScreen(part.center.vec)
            val minSide = minOf(part.size.w.mm, part.size.h.mm) * state.scale
            if (label.size.width < maxOf(part.size.w.mm, part.size.h.mm) * state.scale && label.size.height < minSide) {
                drawText(label, topLeft = c - Offset(label.size.width / 2f, label.size.height / 2f))
            }
        }
        state.selectedPart()?.let { drawRotationHandle(state, it, palette) }
    }
}

private class CanvasPalette(
    val background: Color,
    val gridMinor: Color,
    val gridMajor: Color,
    val axis: Color,
    val partFill: Color,
    val partStroke: Color,
    val selection: Color,
    val overlap: Color,
    val text: Color,
)

private fun DrawScope.drawGrid(state: BenchState, p: CanvasPalette) {
    val scale = state.scale
    // 화면에서 선 간격이 6px 이상인 가장 작은 단위(1, 10, 100mm…)를 보조선으로 쓴다.
    var minor = 1.0
    while (minor * scale < 6.0) minor *= 10.0
    val major = minor * 10.0
    val topLeft = state.toWorld(Offset.Zero)
    val bottomRight = state.toWorld(Offset(size.width, size.height))

    fun lines(step: Double, color: Color, width: Float) {
        var x = floor(topLeft.x / step) * step
        while (x <= ceil(bottomRight.x / step) * step) {
            val sx = state.toScreen(Vec2(x, 0.0)).x
            drawLine(color, Offset(sx, 0f), Offset(sx, size.height), width)
            x += step
        }
        var y = floor(topLeft.y / step) * step
        while (y <= ceil(bottomRight.y / step) * step) {
            val sy = state.toScreen(Vec2(0.0, y)).y
            drawLine(color, Offset(0f, sy), Offset(size.width, sy), width)
            y += step
        }
    }
    lines(minor, p.gridMinor, 1f)
    lines(major, p.gridMajor, 1f)
    val origin = state.toScreen(Vec2(0.0, 0.0))
    drawLine(p.axis, Offset(origin.x, 0f), Offset(origin.x, size.height), 1.5f)
    drawLine(p.axis, Offset(0f, origin.y), Offset(size.width, origin.y), 1.5f)
}

private fun DrawScope.drawPart(state: BenchState, part: Part, p: CanvasPalette, overlap: Boolean, selected: Boolean) {
    val pts = part.footprint().map(state::toScreen)
    val path = Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
        close()
    }
    drawPath(path, p.partFill)
    // 겹침(빨강)을 굵게 먼저 그리고 선택(파랑)을 안쪽에 얹어 둘 다 보이게 한다.
    if (overlap) drawPath(path, p.overlap, style = Stroke(width = if (selected) 5f else 2f))
    when {
        selected -> drawPath(path, p.selection, style = Stroke(width = 2f))
        !overlap -> drawPath(path, p.partStroke, style = Stroke(width = 1f))
    }
}

/** 회전 핸들의 화면 위치: 부품 위쪽 변 가운데에서 바깥쪽으로 일정 px. */
internal fun rotationHandle(state: BenchState, part: Part): Pair<Offset, Offset> {
    val gapMm = BenchState.HANDLE_GAP_PX / state.scale
    val c = part.center.vec
    val edge = c + Vec2(0.0, -part.size.h.mm / 2).rotated(part.rotation)
    val knob = c + Vec2(0.0, -part.size.h.mm / 2 - gapMm).rotated(part.rotation)
    return state.toScreen(edge) to state.toScreen(knob)
}

private fun DrawScope.drawRotationHandle(state: BenchState, part: Part, p: CanvasPalette) {
    val (edge, knob) = rotationHandle(state, part)
    drawLine(p.selection, edge, knob, 1.5f)
    drawCircle(p.background, BenchState.HANDLE_RADIUS_PX, knob)
    drawCircle(p.selection, BenchState.HANDLE_RADIUS_PX, knob, style = Stroke(2f))
}

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.handlePointer(
    state: BenchState,
    onFocusRequest: () -> Unit,
) {
    awaitPointerEventScope {
        var gesture: Gesture = Gesture.None
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull() ?: continue
            val pos = change.position
            val free = event.keyboardModifiers.isAltPressed
            when (event.type) {
                PointerEventType.Press -> {
                    onFocusRequest()
                    gesture = beginGesture(state, pos, primary = event.buttons.isPrimaryPressed)
                    change.consume()
                }

                PointerEventType.Move -> {
                    state.cursor = state.toWorld(pos)
                    continueGesture(state, gesture, pos, free)
                }

                PointerEventType.Release -> {
                    if (gesture is Gesture.Move || gesture is Gesture.Rotate) state.commit()
                    gesture = Gesture.None
                }

                PointerEventType.Scroll -> {
                    val dy = change.scrollDelta.y
                    if (dy != 0f) state.zoomBy(1.15.pow(-dy.toDouble()), pos)
                    change.consume()
                }

                PointerEventType.Exit -> if (gesture == Gesture.None) state.cursor = null
            }
        }
    }
}

private fun beginGesture(state: BenchState, pos: Offset, primary: Boolean): Gesture {
    if (!primary) return Gesture.Pan(pos, state.pan)
    val world = state.toWorld(pos)
    state.selectedPart()?.let { sel ->
        val (_, knob) = rotationHandle(state, sel)
        if (hypot(pos.x - knob.x, pos.y - knob.y) <= BenchState.HANDLE_RADIUS_PX + 4f) {
            return Gesture.Rotate(sel, pointerAngle(sel, world))
        }
    }
    val hit = state.layout.topmostAt(world)
    return if (hit != null) {
        state.selected = hit.id
        Gesture.Move(hit, hit.center.vec - world)
    } else {
        state.selected = null
        Gesture.Pan(pos, state.pan)
    }
}

private fun continueGesture(state: BenchState, gesture: Gesture, pos: Offset, free: Boolean) {
    when (gesture) {
        Gesture.None -> Unit
        is Gesture.Pan -> state.pan = gesture.startPan + (pos - gesture.startPointer)
        is Gesture.Move -> {
            val c = state.toWorld(pos) + gesture.grab
            var moved = gesture.part.copy(center = Point.mm(c.x, c.y))
            if (!free) moved = moved.snappedToGrid(state.snapStep)
            state.preview(state.layout.update(moved.id) { moved })
        }

        is Gesture.Rotate -> {
            val delta = pointerAngle(gesture.part, state.toWorld(pos)) - gesture.startPointerAngle
            var angle = gesture.part.rotation + Angle.rad(delta)
            if (!free) angle = angle.snap(BenchState.ROTATE_SNAP)
            state.preview(state.layout.update(gesture.part.id) { it.copy(rotation = angle) })
        }
    }
}

private fun pointerAngle(part: Part, world: Vec2): Double {
    val d = world - part.center.vec
    return atan2(d.y, d.x)
}
