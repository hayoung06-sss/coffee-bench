package com.hayoung.coffeebench.render2d

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.sp
import com.hayoung.coffeebench.core.Connection
import com.hayoung.coffeebench.core.Joint
import com.hayoung.coffeebench.core.PinRef
import com.hayoung.coffeebench.core.Severity
import com.hayoung.coffeebench.core.pathOf
import com.hayoung.coffeebench.core.pinPosition
import com.hayoung.coffeebench.core.pinWorld
import com.hayoung.coffeebench.core.vec
import kotlin.math.sqrt

internal val WarningOrange = Color(0xFFF57C00)
private val NetHighlight = Color(0xFFFFC107)
private val InsertedGreen = Color(0xFF2E7D32)
private val SolderSilver = Color(0xFF9E9E9E)
private val ShrinkBlack = Color(0xFF263238)

private fun severityColor(s: Severity) = if (s == Severity.Error) OverlapRed else WarningOrange

/**
 * 연결선, 핀, 검사 표시, 그리고 연결 도구로 그리는 중인 선을 그린다.
 * 핀은 2.54mm 간격이 화면에서 6px 이상일 때만 그린다.
 */
internal fun DrawScope.drawElectrical(state: BenchState, tm: TextMeasurer, selection: Color, background: Color, text: Color) {
    val layout = state.layout
    val a = state.analysis
    val scale = state.scale

    // 문제가 있는 연결·핀: 가장 심한 것으로 색을 정한다. 검사 탭에서 고른 문제만 보일 때는 그것만.
    val issues = state.focusedIssue?.let { listOf(it) } ?: a.issues
    val connSeverity = HashMap<com.hayoung.coffeebench.core.ConnId, Severity>()
    val pinSeverity = HashMap<PinRef, Severity>()
    for (i in issues) {
        i.connections.forEach { c -> connSeverity[c] = minOf(connSeverity[c] ?: Severity.Warning, i.severity) }
        i.pins.forEach { p -> pinSeverity[p] = minOf(pinSeverity[p] ?: Severity.Warning, i.severity) }
    }
    val hoverNet = state.hoverPin?.let(a::netOf)

    // --- 연결선 ---
    for (c in layout.connections) {
        val path = layout.pathOf(c)?.map(state::toScreen) ?: continue
        val w = maxOf(1.5f, (c.medium.widthMm * scale).toFloat())
        val p = Path().apply {
            moveTo(path[0].x, path[0].y)
            path.drop(1).forEach { lineTo(it.x, it.y) }
        }
        fun stroke(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val inHoverNet = hoverNet != null && c.from in hoverNet.pins
        if (inHoverNet) drawPath(p, NetHighlight.copy(alpha = 0.6f), style = stroke(w + 6f))
        connSeverity[c.id]?.let { drawPath(p, severityColor(it).copy(alpha = 0.55f), style = stroke(w + 5f)) }
        if (c.id == state.selectedConnection) drawPath(p, selection, style = stroke(w + 3f))
        drawPath(p, Color(0xFF000000.toInt() or c.color.value), style = stroke(w))
        drawJoints(state, c, path)
        if (c.id == state.selectedConnection) {
            c.waypoints.forEach { wp ->
                val sp = state.toScreen(wp.vec)
                drawCircle(background, BenchState.WAYPOINT_RADIUS_PX, sp)
                drawCircle(selection, BenchState.WAYPOINT_RADIUS_PX, sp, style = Stroke(2f))
            }
        }
    }

    // --- 핀 ---
    val showPins = 2.54 * scale >= 6.0
    if (showPins) {
        val r = maxOf(1.5f, (0.35 * scale).toFloat())
        for (part in layout.parts) {
            if (!layout.isVisible(part)) continue
            val board = part.spec.electrical.acceptsInserts
            for (pin in part.spec.electrical.pins) {
                val ref = PinRef(part.id, pin.id)
                val sp = state.toScreen(part.pinPosition(pin))
                val inNet = hoverNet != null && ref in hoverNet.pins
                when {
                    board -> drawCircle(if (inNet) NetHighlight else Color(0x55000000), r * 0.7f, sp)
                    else -> {
                        drawCircle(Color(0xFFB0874F), r, sp) // 금속 핀
                        drawCircle(Color(0xFF5D4037), r, sp, style = Stroke(1f))
                    }
                }
                if (ref in a.inserts) drawCircle(InsertedGreen, r + 2f, sp, style = Stroke(1.5f))
                if (inNet && !board) drawCircle(NetHighlight, r + 3f, sp, style = Stroke(2f))
                pinSeverity[ref]?.let { drawCircle(severityColor(it), r + 4f, sp, style = Stroke(2f)) }
            }
        }
    }

    // --- 그리는 중인 연결 ---
    state.draft?.let { d ->
        val start = layout.pinWorld(d.from) ?: return@let
        val pts = (listOf(start) + d.waypoints.map { it.vec } + listOfNotNull(state.cursor)).map(state::toScreen)
        val p = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            pts.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(
            p, Color(0xFF000000.toInt() or state.lastColor.value),
            style = Stroke(maxOf(1.5f, (state.lastMedium.widthMm * scale).toFloat()), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))),
        )
        drawCircle(selection, 5f, pts[0], style = Stroke(2f))
    }

    // --- 핀 이름 말풍선 ---
    state.hoverPin?.let { ref ->
        val pos = layout.pinWorld(ref) ?: return@let
        val net = a.netOf(ref)
        val label = a.pinLabel(ref) + (net?.let { "  ·  넷 ${it.name}" } ?: "") +
            (a.inserts[ref]?.let { "  ·  ${a.pinLabel(it)}에 꽂힘" } ?: "")
        val m = tm.measure(label, TextStyle(fontSize = 11.sp, color = text))
        val sp = state.toScreen(pos) + Offset(10f, -10f - m.size.height)
        drawRoundRect(background.copy(alpha = 0.95f), sp - Offset(4f, 2f), Size(m.size.width + 8f, m.size.height + 4f), CornerRadius(4f))
        drawRoundRect(selection, sp - Offset(4f, 2f), Size(m.size.width + 8f, m.size.height + 4f), CornerRadius(4f), style = Stroke(1f))
        drawText(m, topLeft = sp)
    }
}

/** 연결 끝 표시: 납땜이면 은색 점(드러난 금속), 열수축이면 검은 슬리브. */
private fun DrawScope.drawJoints(state: BenchState, c: Connection, path: List<Offset>) {
    if (path.size < 2) return
    val ends = listOf(path[0] to path[1], path.last() to path[path.size - 2])
    when (val j = c.joint) {
        Joint.Plug -> Unit
        Joint.Solder -> ends.forEach { (e, _) ->
            drawCircle(SolderSilver, (Connection.EXPOSED_RADIUS_MM * state.scale).toFloat().coerceAtLeast(2f), e)
        }
        is Joint.SolderHeatShrink -> ends.forEach { (e, toward) ->
            val d = toward - e
            val len = sqrt(d.x * d.x + d.y * d.y)
            if (len == 0f) return@forEach
            val sleeve = minOf(len, (j.tubeLenMm * state.scale).toFloat())
            val end = e + d * (sleeve / len)
            drawLine(ShrinkBlack, e, end, (j.tubeDiaMm * state.scale).toFloat().coerceAtLeast(3f), cap = StrokeCap.Round)
        }
    }
}
