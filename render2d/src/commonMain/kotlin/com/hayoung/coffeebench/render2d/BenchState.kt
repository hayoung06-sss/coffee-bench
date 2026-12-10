package com.hayoung.coffeebench.render2d

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.hayoung.coffeebench.core.Analysis
import com.hayoung.coffeebench.core.Angle
import com.hayoung.coffeebench.core.ConnId
import com.hayoung.coffeebench.core.Connection
import com.hayoung.coffeebench.core.Issue
import com.hayoung.coffeebench.core.Joint
import com.hayoung.coffeebench.core.Medium
import com.hayoung.coffeebench.core.PinRef
import com.hayoung.coffeebench.core.Props
import com.hayoung.coffeebench.core.Rgb
import com.hayoung.coffeebench.core.pathOf
import com.hayoung.coffeebench.core.pinPosition
import com.hayoung.coffeebench.core.Bounds
import com.hayoung.coffeebench.core.GroupId
import com.hayoung.coffeebench.core.History
import com.hayoung.coffeebench.core.Layout
import com.hayoung.coffeebench.core.Length
import com.hayoung.coffeebench.core.Part
import com.hayoung.coffeebench.core.PartId
import com.hayoung.coffeebench.core.PartSpec
import com.hayoung.coffeebench.core.Point
import com.hayoung.coffeebench.core.SetId
import com.hayoung.coffeebench.core.Vec2

/** 작업대 도구. */
enum class Tool { Select, Connect }

/** 연결 도구로 그리는 중인 연결: 시작 핀과 지금까지 찍은 꺾임점. */
data class ConnectDraft(val from: PinRef, val waypoints: List<Point>)

/** 스냅 간격 선택지. */
val SnapSteps: List<Length> = listOf(Length.mm(0.1), Length.mm(0.5), Length.mm(1), Length.mm(2.54))

/**
 * 작업대 화면의 상태. 배치(실행 취소 기록 포함), 선택, 화면 위치·배율.
 *
 * 화면 좌표 = 작업대 mm × [scale] + [pan]. [zoom] 1.0이 실제 크기다.
 */
class BenchState(initial: Layout = Layout()) {
    var history by mutableStateOf(History(initial))
        private set
    val layout: Layout get() = history.present

    /** 마지막으로 저장(또는 불러온) 배치. 현재와 다르면 저장 안 한 변경이 있다. */
    var savedLayout by mutableStateOf(initial)
        private set
    val isDirty: Boolean get() = layout != savedLayout

    var selection by mutableStateOf<Set<PartId>>(emptySet())
    var zoom by mutableStateOf(1.0)
        private set
    var pan by mutableStateOf(Offset(48f, 48f))
    var snapStep by mutableStateOf(Length.mm(1))
    /** 마우스가 가리키는 작업대 좌표(mm). 캔버스 밖이면 null. */
    var cursor by mutableStateOf<Vec2?>(null)
    /** 캔버스 크기(px). */
    var viewSize by mutableStateOf(Size.Zero)
    /** 캔버스 왼쪽 위의 창 기준 위치(px). 라이브러리에서 끌어다 놓을 때 쓴다. */
    var canvasOrigin by mutableStateOf(Offset.Zero)
    /** Space를 누르고 있으면 왼쪽 드래그가 화면 이동이 된다. */
    var spaceHeld by mutableStateOf(false)
    // --- 3단계: 연결 ---

    var tool by mutableStateOf(Tool.Select)
        private set
    var draft by mutableStateOf<ConnectDraft?>(null)
    /** 선택한 연결(부품 선택과 함께 쓰지 않는다). */
    var selectedConnection by mutableStateOf<ConnId?>(null)
    /** 마우스가 올라간 핀. 핀 이름과 넷을 강조한다. */
    var hoverPin by mutableStateOf<PinRef?>(null)
    /** 검사 탭에서 고른 문제. 작업대에서 강조한다. */
    var focusedIssue by mutableStateOf<Issue?>(null)
    /** 새 연결의 종류: 마지막으로 쓴 것을 이어 쓴다. */
    var lastMedium: Medium by mutableStateOf(Medium.Dupont(200, "mm"))
    var lastJoint: Joint by mutableStateOf(Joint.Plug)
    var lastColor by mutableStateOf(Rgb(0xD32F2F))

    /** 넷·검사 결과. 배치가 바뀔 때만 다시 계산한다. */
    val analysis: Analysis by derivedStateOf { Analysis(layout) }

    /** 우클릭 메뉴를 연 캔버스 안 위치(px). 닫혀 있으면 null. */
    var contextMenuAt by mutableStateOf<Offset?>(null)
    /** 사각형 선택 중인 화면 영역. */
    var marquee by mutableStateOf<Pair<Offset, Offset>?>(null)

    /** 보정값(px/mm). 화면이 넘겨준다. */
    var pxPerMm by mutableStateOf(96.0 / 25.4)
    val scale: Double get() = pxPerMm * zoom

    fun toScreen(p: Vec2) = Offset((p.x * scale + pan.x).toFloat(), (p.y * scale + pan.y).toFloat())
    fun toWorld(o: Offset) = Vec2((o.x - pan.x) / scale, (o.y - pan.y) / scale)
    val viewCenterWorld: Vec2 get() = toWorld(Offset(viewSize.width / 2, viewSize.height / 2))

    fun selectedParts(): List<Part> = layout.parts(selection)
    fun singleSelected(): Part? = selection.singleOrNull()?.let(layout::part)
    fun selectionBounds(): Bounds? = layout.boundsOf(selection)

    // --- 보기 ---

    /** [anchor] 화면 위치가 가리키는 작업대 점을 고정한 채 배율을 바꾼다. */
    fun zoomBy(factor: Double, anchor: Offset) {
        val newZoom = (zoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val f = (newZoom / zoom).toFloat()
        pan = anchor - (anchor - pan) * f
        zoom = newZoom
    }

    fun resetZoom() = zoomBy(1.0 / zoom, Offset(viewSize.width / 2, viewSize.height / 2))

    // --- 기록 ---

    fun edit(newLayout: Layout) {
        history = history.push(newLayout)
        dropStaleSelection()
    }

    fun preview(newLayout: Layout) {
        history = history.preview(newLayout)
    }

    fun commit() {
        history = history.commit()
    }

    fun undo() {
        history = history.undo()
        dropStaleSelection()
    }

    fun redo() {
        history = history.redo()
        dropStaleSelection()
    }

    /** 파일을 열었을 때: 기록을 새로 시작한다. */
    fun load(newLayout: Layout) {
        history = History(newLayout)
        savedLayout = newLayout
        selection = emptySet()
    }

    fun markSaved() {
        history = history.commit()
        savedLayout = layout
    }

    private fun dropStaleSelection() {
        val alive = selection.filter { layout.part(it) != null }.toSet()
        if (alive != selection) selection = alive
        if (selectedConnection != null && layout.connection(selectedConnection!!) == null) selectedConnection = null
    }

    // --- 선택 ---

    /** 클릭으로 선택할 단위: 가장 바깥 묶음 전체. [direct]면 묶음을 무시하고 그 부품만. */
    fun unitOf(p: Part, direct: Boolean): Set<PartId> = if (direct) setOf(p.id) else layout.selectionFor(p)

    fun selectAll() {
        selection = layout.parts.filter(layout::isVisible).map { it.id }.toSet()
    }

    // --- 편집 ---

    /** [spec]을 [at](없으면 화면 가운데)에 놓는다. 격자 스냅을 적용한다. */
    fun place(spec: PartSpec, at: Vec2? = null) {
        val c = at ?: viewCenterWorld
        val (l, id) = layout.add(spec, Point.mm(c.x, c.y))
        val p = l.part(id)!!
        val snapped = l.update(id) { it.translate(com.hayoung.coffeebench.core.snapOffset(p.bounds(), snapStep)) }
        edit(snapped)
        selection = setOf(id)
    }

    fun deleteSelected() {
        if (selectedConnection != null) return deleteSelectedConnection()
        if (selection.isEmpty()) return
        edit(layout.remove(selection))
        selection = emptySet()
    }

    fun duplicateSelected() {
        if (selection.isEmpty()) return
        val offset = Length.mm(5).let { Point(it, it) }
        val (l, copies) = layout.duplicate(selection, offset)
        edit(l)
        selection = copies
    }

    /** 선택 전체를 경계 상자 중심 기준으로 돌린다. 부품 하나면 그 부품 중심. */
    fun rotateSelected(delta: Angle) {
        val pivot = singleSelected()?.center?.let { Vec2(it.x.mm, it.y.mm) } ?: selectionBounds()?.center ?: return
        edit(layout.rotate(selection, pivot, delta))
    }

    /** 지금 선택을 새 묶음으로 묶을 수 있는지(이미 묶음 하나와 같은 선택이면 불가). */
    val canGroup: Boolean get() = layout.groupParts(selection, "") != null

    fun groupSelected(): GroupId? {
        val (l, g) = layout.groupParts(selection, "묶음 ${layout.groups.size + 1}") ?: return null
        edit(l)
        return g
    }

    /** 선택에 포함된 가장 바깥 묶음들을 한 단계 푼다. */
    fun ungroupSelected() {
        val roots = selectedParts().mapNotNull(layout::rootGroupOf).toSet()
        if (roots.isEmpty()) return
        edit(roots.fold(layout) { l, g -> l.ungroup(g) })
    }

    fun bringSelectionToFront() {
        if (selection.isNotEmpty()) edit(layout.bringToFront(selection))
    }

    // --- 연결 ---

    /** 화면 위치에서 가장 가까운 핀(반지름 [PIN_HIT_PX] 안). 부품 핀을 브레드보드 구멍보다 먼저 고른다. */
    fun pinAt(screen: Offset): PinRef? {
        val world = toWorld(screen)
        val limit = PIN_HIT_PX / scale
        var best: Triple<PinRef, Double, Boolean>? = null
        for (p in layout.parts) {
            if (!layout.isVisible(p)) continue
            val hole = p.spec.electrical.acceptsInserts
            for (pin in p.spec.electrical.pins) {
                val d = Analysis.dist(world, p.pinPosition(pin))
                if (d > limit) continue
                val b = best
                val better = b == null || (b.third && !hole) || (b.third == hole && d < b.second)
                if (better) best = Triple(PinRef(p.id, pin.id), d, hole)
            }
        }
        return best?.first
    }

    /** 화면 위치에 걸치는 연결(선 굵기와 [CONN_HIT_PX] 중 큰 쪽 안). */
    fun connectionAt(screen: Offset): ConnId? {
        val world = toWorld(screen)
        return layout.connections.lastOrNull { c ->
            val path = layout.pathOf(c) ?: return@lastOrNull false
            val tol = maxOf(c.medium.widthMm / 2, CONN_HIT_PX / scale)
            path.zipWithNext().any { (a, b) -> Analysis.distToSegment(world, a, b) <= tol }
        }?.id
    }

    fun selectConnection(id: ConnId?) {
        selectedConnection = id
        if (id != null) selection = emptySet()
    }

    fun switchTool(t: Tool) {
        tool = t
        draft = null
    }

    /** 연결 도구: 첫 핀이면 시작, 두 번째 핀이면 연결을 만든다. */
    fun clickPinInConnectTool(pin: PinRef) {
        val d = draft
        if (d == null) {
            draft = ConnectDraft(pin, emptyList())
            return
        }
        val made = layout.connect(d.from, pin, lastMedium, lastJoint, d.waypoints, lastColor)
        draft = null
        if (made != null) {
            edit(made.first)
            selectConnection(made.second)
        }
    }

    fun addDraftWaypoint(world: Vec2, free: Boolean) {
        val d = draft ?: return
        var p = Point.mm(world.x, world.y)
        if (!free) p = Point(p.x.snap(snapStep), p.y.snap(snapStep))
        draft = d.copy(waypoints = d.waypoints + p)
    }

    fun deleteSelectedConnection() {
        val id = selectedConnection ?: return
        edit(layout.removeConnections(setOf(id)))
        selectedConnection = null
    }

    fun updateConnection(id: ConnId, transform: (Connection) -> Connection) = edit(layout.updateConnection(id, transform))

    fun setPartState(id: PartId, state: String) =
        updatePart(id) { it.copy(spec = it.spec.copy(props = it.spec.props + (Props.STATE to state))) }

    fun setHidden(ids: Set<PartId>, hidden: Boolean) = edit(layout.updateParts(ids) { it.copy(hidden = hidden) })

    fun updatePart(id: PartId, transform: (Part) -> Part) = edit(layout.update(id, transform))

    fun addSetFromSelection(name: String): SetId {
        val (l, s) = layout.addSet(name)
        edit(l.setMembership(selection, s, true))
        return s
    }

    companion object {
        const val MIN_ZOOM = 0.05
        const val MAX_ZOOM = 50.0
        val ROTATE_SNAP: Angle = Angle.deg(15)
        /** 회전 핸들이 위쪽 변에서 떨어진 거리(px). */
        const val HANDLE_GAP_PX = 28f
        const val HANDLE_RADIUS_PX = 7f
        /** 핀을 클릭으로 잡는 반지름(px). */
        const val PIN_HIT_PX = 7.0
        /** 연결선을 클릭으로 잡는 최소 거리(px). */
        const val CONN_HIT_PX = 5.0
        /** 꺾임점 손잡이 반지름(px). */
        const val WAYPOINT_RADIUS_PX = 5f
    }
}
