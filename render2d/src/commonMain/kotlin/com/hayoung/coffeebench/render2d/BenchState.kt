package com.hayoung.coffeebench.render2d

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.hayoung.coffeebench.core.Angle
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
    }
}
