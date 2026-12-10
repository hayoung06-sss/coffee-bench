package com.hayoung.coffeebench.render2d

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.hayoung.coffeebench.core.Angle
import com.hayoung.coffeebench.core.Bounds
import com.hayoung.coffeebench.core.ConnId
import com.hayoung.coffeebench.core.Layout
import com.hayoung.coffeebench.core.Part
import com.hayoung.coffeebench.core.PartId
import com.hayoung.coffeebench.core.pathOf
import com.hayoung.coffeebench.core.Point
import com.hayoung.coffeebench.core.Vec2
import com.hayoung.coffeebench.core.snapOffset
import com.hayoung.coffeebench.core.vec
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow

private sealed interface Gesture {
    data object None : Gesture
    /**
     * 화면 이동. [contextClick]이면 오른쪽 버튼으로 시작한 것으로, 거의 움직이지 않고 떼면
     * 이동 대신 우클릭 메뉴를 연다.
     */
    data class Pan(val startPointer: Offset, val startPan: Offset, val contextClick: Boolean = false) : Gesture
    /** 선택 부품들을 옮기는 중. [start]는 시작 시점 배치(꺾임점도 함께 옮긴다). */
    data class Move(val ids: Set<PartId>, val start: Layout, val startWorld: Vec2, val startBounds: Bounds) : Gesture
    data class Rotate(val ids: Set<PartId>, val single: Part?, val start: Layout, val pivot: Vec2, val startPointerAngle: Double) : Gesture
    /** 선택한 연결의 꺾임점 [index]를 끄는 중. */
    data class Waypoint(val conn: ConnId, val index: Int, val start: Layout) : Gesture
    /** 연결선을 눌렀다. 끌기 시작하면 [segment] 자리에 꺾임점을 새로 만든다. */
    data class Bend(val conn: ConnId, val segment: Int, val startPointer: Offset, val start: Layout) : Gesture
    data class Marquee(val start: Offset, val base: Set<PartId>) : Gesture
}

/** 회전 핸들을 붙일 틀: 부품 하나면 그 부품, 여럿이면 선택 경계 상자. */
private data class Frame(val center: Vec2, val halfHeight: Double, val rotation: Angle)

private fun BenchState.selectionFrame(): Frame? {
    singleSelected()?.let { return Frame(it.center.vec, it.size.h.mm / 2, it.rotation) }
    val b = selectionBounds() ?: return null
    return Frame(b.center, (b.maxY - b.minY) / 2, Angle.ZERO)
}

/** 회전 핸들의 화면 위치: (위쪽 변 가운데, 손잡이). */
private fun BenchState.rotationHandle(): Pair<Offset, Offset>? {
    val f = selectionFrame() ?: return null
    val gapMm = BenchState.HANDLE_GAP_PX / scale
    val edge = f.center + Vec2(0.0, -f.halfHeight).rotated(f.rotation)
    val knob = f.center + Vec2(0.0, -f.halfHeight - gapMm).rotated(f.rotation)
    return toScreen(edge) to toScreen(knob)
}

/**
 * 위에서 본 작업대.
 *
 * - 클릭: 부품 선택(묶음이면 가장 바깥 묶음 전체), Ctrl+클릭: 묶음 무시하고 그 부품만, Shift+클릭: 선택에 더하기/빼기
 * - 부품 드래그: 선택 전체 이동(격자 스냅, Alt로 끄기)
 * - 회전 핸들 드래그: 회전(15° 스냅, Alt로 끄기)
 * - 빈 곳 드래그: 사각형 선택(사각형에 닿은 부품, 묶음은 전체. Shift로 더하기)
 * - 가운데·오른쪽 버튼 드래그, Space+드래그: 화면 이동
 * - 휠, 터치패드 핀치: 커서 위치 기준 확대·축소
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
        partFill = colors.primaryContainer,
        partStroke = colors.onSurfaceVariant,
        selection = colors.primary,
        overlap = OverlapRed,
        text = colors.onSurface,
    )

    Canvas(
        modifier
            // 캔버스 밖(패널·툴바)으로 그리지 않는다.
            .clipToBounds()
            .testTag(BENCH_CANVAS_TAG)
            .onSizeChanged { state.viewSize = Size(it.width.toFloat(), it.height.toFloat()) }
            .onGloballyPositioned { state.canvasOrigin = it.boundsInWindow().topLeft }
            .pointerInput(state) { handlePointer(state, onFocusRequest) },
    ) {
        drawRect(palette.background)
        drawGrid(state, palette)
        val layout = state.layout
        val overlapping = layout.overlappingIds()
        for (part in layout.parts) {
            val visible = layout.isVisible(part)
            val selected = part.id in state.selection
            if (visible) drawPart(state, part, palette, overlap = part.id in overlapping, selected = selected)
            else if (selected) drawHiddenSelected(state, part, palette)
        }
        for (part in layout.parts) {
            if (!layout.isVisible(part)) continue
            val label = textMeasurer.measure(part.name, TextStyle(fontSize = 11.sp, color = palette.text))
            val c = state.toScreen(part.center.vec)
            val longSide = maxOf(part.size.w.mm, part.size.h.mm) * state.scale
            val shortSide = minOf(part.size.w.mm, part.size.h.mm) * state.scale
            if (label.size.width < longSide && label.size.height < shortSide) {
                drawText(label, topLeft = c - Offset(label.size.width / 2f, label.size.height / 2f))
            }
        }
        drawElectrical(state, textMeasurer, palette.selection, palette.background, palette.text)
        if (state.selection.size > 1) {
            state.selectionBounds()?.let { b ->
                val tl = state.toScreen(Vec2(b.minX, b.minY))
                val br = state.toScreen(Vec2(b.maxX, b.maxY))
                drawRect(
                    palette.selection, tl, Size(br.x - tl.x, br.y - tl.y),
                    style = Stroke(1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))),
                )
            }
        }
        state.rotationHandle()?.let { (edge, knob) ->
            drawLine(palette.selection, edge, knob, 1.5f)
            drawCircle(palette.background, BenchState.HANDLE_RADIUS_PX, knob)
            drawCircle(palette.selection, BenchState.HANDLE_RADIUS_PX, knob, style = Stroke(2f))
        }
        state.marquee?.let { (a, b) ->
            val tl = Offset(minOf(a.x, b.x), minOf(a.y, b.y))
            val size = Size(kotlin.math.abs(a.x - b.x), kotlin.math.abs(a.y - b.y))
            drawRect(palette.selection.copy(alpha = 0.08f), tl, size)
            drawRect(palette.selection, tl, size, style = Stroke(1f))
        }
    }
}

/** 테스트에서 캔버스를 찾는 태그. */
const val BENCH_CANVAS_TAG = "bench-canvas"

internal val OverlapRed = Color(0xFFD32F2F)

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

private fun partPath(state: BenchState, part: Part): Path {
    val pts = part.footprint().map(state::toScreen)
    return Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
        close()
    }
}

private fun DrawScope.drawPart(state: BenchState, part: Part, p: CanvasPalette, overlap: Boolean, selected: Boolean) {
    val path = partPath(state, part)
    val fill = part.spec.color?.let { Color(0xFF000000.toInt() or it.value).copy(alpha = 0.35f) } ?: p.partFill.copy(alpha = 0.55f)
    drawPath(path, fill)
    // 겹침(빨강)을 굵게 먼저 그리고 선택(파랑)을 안쪽에 얹어 둘 다 보이게 한다.
    if (overlap) drawPath(path, p.overlap, style = Stroke(width = if (selected) 5f else 2f))
    when {
        selected -> drawPath(path, p.selection, style = Stroke(width = 2f))
        !overlap -> drawPath(path, p.partStroke, style = Stroke(width = 1f))
    }
}

/** 숨긴 부품을 목록에서 선택했을 때: 점선 외곽만. */
private fun DrawScope.drawHiddenSelected(state: BenchState, part: Part, p: CanvasPalette) {
    drawPath(
        partPath(state, part), p.selection,
        style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))),
    )
}

private suspend fun PointerInputScope.handlePointer(state: BenchState, onFocusRequest: () -> Unit) {
    awaitPointerEventScope {
        var gesture: Gesture = Gesture.None
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull() ?: continue
            val pos = change.position
            val mods = event.keyboardModifiers
            when (event.type) {
                PointerEventType.Press -> {
                    onFocusRequest()
                    state.contextMenuAt = null
                    val panRequested = !event.buttons.isPrimaryPressed || state.spaceHeld
                    if (event.buttons.isSecondaryPressed && state.draft != null) {
                        // 그리던 연결을 우클릭으로 취소한다.
                        state.draft = null
                        gesture = Gesture.None
                        change.consume()
                        continue
                    }
                    gesture = if (!panRequested && state.tool == Tool.Connect) {
                        val pin = state.pinAt(pos)
                        if (pin != null) state.clickPinInConnectTool(pin)
                        else state.addDraftWaypoint(state.toWorld(pos), free = mods.isAltPressed)
                        Gesture.None
                    } else if (panRequested) {
                        Gesture.Pan(pos, state.pan, contextClick = event.buttons.isSecondaryPressed && !state.spaceHeld)
                    } else {
                        beginGesture(state, pos, ctrl = mods.isCtrlPressed, shift = mods.isShiftPressed)
                    }
                    change.consume()
                }

                PointerEventType.Move -> {
                    state.cursor = state.toWorld(pos)
                    if (gesture == Gesture.None) state.hoverPin = state.pinAt(pos)
                    gesture = continueGesture(state, gesture, pos, free = mods.isAltPressed)
                }

                PointerEventType.Release -> {
                    when (val g = gesture) {
                        is Gesture.Move, is Gesture.Rotate, is Gesture.Waypoint -> state.commit()
                        is Gesture.Marquee -> state.marquee = null
                        is Gesture.Pan -> if (g.contextClick && (pos - g.startPointer).getDistance() <= CLICK_SLOP_PX) {
                            state.pan = g.startPan
                            openContextMenu(state, pos)
                        }
                        else -> Unit
                    }
                    gesture = Gesture.None
                }

                PointerEventType.Scroll -> {
                    // 휠(Ctrl+휠, 터치패드 핀치 포함)은 커서 위치 기준 확대·축소.
                    val dy = change.scrollDelta.y
                    if (dy != 0f) state.zoomBy(1.15.pow(-dy.toDouble()), pos)
                    change.consume()
                }

                PointerEventType.Exit -> if (gesture == Gesture.None) {
                    state.cursor = null
                    state.hoverPin = null
                }
            }
        }
    }
}

/** 오른쪽 버튼을 이만큼 이하로 움직이고 떼면 클릭(메뉴)으로 본다. */
private const val CLICK_SLOP_PX = 4f

/** 부품 위에서 우클릭: 그 부품이 선택에 없으면 그 부품(묶음 단위)을 선택하고 메뉴를 연다. 빈 곳이면 열지 않는다. */
private fun openContextMenu(state: BenchState, pos: Offset) {
    val hit = state.layout.topmostAt(state.toWorld(pos)) ?: return
    if (hit.id !in state.selection) state.selection = state.unitOf(hit, direct = false)
    state.contextMenuAt = pos
}

private fun beginGesture(state: BenchState, pos: Offset, ctrl: Boolean, shift: Boolean): Gesture {
    val world = state.toWorld(pos)
    // 선택한 연결의 꺾임점 손잡이
    state.selectedConnection?.let(state.layout::connection)?.let { c ->
        c.waypoints.forEachIndexed { i, w ->
            val sp = state.toScreen(w.vec)
            if (hypot(pos.x - sp.x, pos.y - sp.y) <= BenchState.WAYPOINT_RADIUS_PX + 3f) return Gesture.Waypoint(c.id, i, state.layout)
        }
    }
    state.rotationHandle()?.let { (_, knob) ->
        if (hypot(pos.x - knob.x, pos.y - knob.y) <= BenchState.HANDLE_RADIUS_PX + 4f) {
            val f = state.selectionFrame()!!
            return Gesture.Rotate(state.selection, state.singleSelected(), state.layout, f.center, pointerAngle(f.center, world))
        }
    }
    // 연결선(부품 위에 그려지므로 먼저 본다)
    state.connectionAt(pos)?.let { id ->
        state.selectConnection(id)
        val path = state.layout.pathOf(state.layout.connection(id)!!)!!
        val seg = path.zipWithNext().withIndex().minBy { (_, ab) -> com.hayoung.coffeebench.core.Analysis.distToSegment(world, ab.first, ab.second) }.index
        return Gesture.Bend(id, seg, pos, state.layout)
    }
    state.selectedConnection = null
    val hit = state.layout.topmostAt(world)
    if (hit == null) {
        val base = if (shift) state.selection else emptySet()
        state.selection = base
        return Gesture.Marquee(pos, base)
    }
    val unit = state.unitOf(hit, direct = ctrl)
    if (shift) {
        state.selection = if (state.selection.containsAll(unit)) state.selection - unit else state.selection + unit
        return Gesture.None
    }
    if (!state.selection.containsAll(unit) || ctrl) state.selection = unit
    return Gesture.Move(state.selection, state.layout, world, state.selectionBounds()!!)
}

private fun continueGesture(state: BenchState, gesture: Gesture, pos: Offset, free: Boolean): Gesture {
    when (gesture) {
        Gesture.None -> Unit
        is Gesture.Pan -> {
            val d = pos - gesture.startPointer
            if (!gesture.contextClick || d.getDistance() > CLICK_SLOP_PX) state.pan = gesture.startPan + d
        }
        is Gesture.Move -> {
            val d = state.toWorld(pos) - gesture.startWorld
            var delta = Point.mm(d.x, d.y)
            if (!free) {
                val b = gesture.startBounds
                val moved = Bounds(b.minX + delta.x.mm, b.minY + delta.y.mm, b.maxX + delta.x.mm, b.maxY + delta.y.mm)
                delta += snapOffset(moved, state.snapStep)
            }
            state.preview(gesture.start.translate(gesture.ids, delta))
        }

        is Gesture.Rotate -> {
            val raw = pointerAngle(gesture.pivot, state.toWorld(pos)) - gesture.startPointerAngle
            var delta = Angle.rad(raw)
            if (!free) {
                // 부품 하나면 결과 각도가, 여럿이면 회전량이 15° 단위가 되게 한다.
                val single = gesture.single
                delta = if (single != null) {
                    (single.rotation + delta).snap(BenchState.ROTATE_SNAP) - single.rotation
                } else {
                    delta.snap(BenchState.ROTATE_SNAP)
                }
            }
            state.preview(gesture.start.rotate(gesture.ids, gesture.pivot, delta))
        }

        is Gesture.Waypoint -> {
            val w = state.toWorld(pos)
            var p = Point.mm(w.x, w.y)
            if (!free) p = Point(p.x.snap(state.snapStep), p.y.snap(state.snapStep))
            state.preview(gesture.start.updateConnection(gesture.conn) { c -> c.copy(waypoints = c.waypoints.mapIndexed { i, o -> if (i == gesture.index) p else o }) })
        }

        is Gesture.Bend -> {
            if ((pos - gesture.startPointer).getDistance() <= CLICK_SLOP_PX) return gesture
            // 끌기 시작: 눌렀던 구간에 꺾임점을 넣고, 이후는 그 꺾임점을 끄는 것으로 바꾼다.
            val inserted = gesture.start.updateConnection(gesture.conn) { c ->
                c.copy(waypoints = c.waypoints.toMutableList().apply { add(gesture.segment, Point.ORIGIN) })
            }
            val next = Gesture.Waypoint(gesture.conn, gesture.segment, inserted)
            return continueGesture(state, next, pos, free)
        }

        is Gesture.Marquee -> {
            state.marquee = gesture.start to pos
            val a = state.toWorld(gesture.start)
            val b = state.toWorld(pos)
            val area = Bounds(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y))
            // 사각형에 닿은 부품을 고른다. 묶음에 속한 부품이면 가장 바깥 묶음 전체.
            val touched = state.layout.visibleTouching(area).flatMap { state.layout.selectionFor(it) }
            state.selection = gesture.base + touched
        }
    }
    return gesture
}

private fun pointerAngle(pivot: Vec2, world: Vec2): Double {
    val d = world - pivot
    return atan2(d.y, d.x)
}
