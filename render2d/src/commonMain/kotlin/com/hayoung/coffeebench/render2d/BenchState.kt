package com.hayoung.coffeebench.render2d

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.hayoung.coffeebench.core.Angle
import com.hayoung.coffeebench.core.History
import com.hayoung.coffeebench.core.Layout
import com.hayoung.coffeebench.core.Length
import com.hayoung.coffeebench.core.Part
import com.hayoung.coffeebench.core.PartId
import com.hayoung.coffeebench.core.PartTemplate
import com.hayoung.coffeebench.core.Point
import com.hayoung.coffeebench.core.Vec2

/** 스냅 간격 선택지. */
val SnapSteps: List<Length> = listOf(Length.mm(0.1), Length.mm(0.5), Length.mm(1), Length.mm(2.54))

/**
 * 작업대 화면의 상태. 배치(실행 취소 기록 포함), 선택, 화면 위치·배율.
 *
 * 화면 좌표 = 작업대 mm × [scale] + [pan]. [zoom] 1.0이 실제 크기다.
 */
class BenchState {
    var history by mutableStateOf(History(Layout()))
        private set
    val layout: Layout get() = history.present

    var selected by mutableStateOf<PartId?>(null)
    var zoom by mutableStateOf(1.0)
        private set
    var pan by mutableStateOf(Offset(48f, 48f))
    var snapStep by mutableStateOf(Length.mm(1))
    /** 마우스가 가리키는 작업대 좌표(mm). 캔버스 밖이면 null. */
    var cursor by mutableStateOf<Vec2?>(null)
    /** 캔버스 크기(px). 새 부품을 화면 가운데에 놓을 때 쓴다. */
    var viewSize by mutableStateOf(Size.Zero)

    /** 보정값(px/mm). 화면이 넘겨준다. */
    var pxPerMm by mutableStateOf(96.0 / 25.4)
    val scale: Double get() = pxPerMm * zoom

    fun toScreen(p: Vec2) = Offset((p.x * scale + pan.x).toFloat(), (p.y * scale + pan.y).toFloat())
    fun toWorld(o: Offset) = Vec2((o.x - pan.x) / scale, (o.y - pan.y) / scale)

    fun selectedPart(): Part? = selected?.let(layout::part)

    // --- 보기 ---

    /** [anchor] 화면 위치가 가리키는 작업대 점을 고정한 채 배율을 바꾼다. */
    fun zoomBy(factor: Double, anchor: Offset) {
        val newZoom = (zoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val f = (newZoom / zoom).toFloat()
        pan = anchor - (anchor - pan) * f
        zoom = newZoom
    }

    fun resetZoom() = zoomBy(1.0 / zoom, Offset(viewSize.width / 2, viewSize.height / 2))

    // --- 편집 ---

    fun edit(newLayout: Layout) {
        history = history.push(newLayout)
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

    fun addPart(template: PartTemplate) {
        val c = toWorld(Offset(viewSize.width / 2, viewSize.height / 2))
        val (l, id) = layout.add(template.name, template.size, Point.mm(c.x, c.y))
        val placed = l.update(id) { it.snappedToGrid(snapStep) }
        edit(placed)
        selected = id
    }

    fun deleteSelected() {
        val id = selected ?: return
        edit(layout.remove(id))
        selected = null
    }

    fun duplicateSelected() {
        val id = selected ?: return
        val offset = Length.mm(5).let { Point(it, it) }
        val (l, newId) = layout.duplicate(id, offset) ?: return
        edit(l)
        selected = newId
    }

    fun rotateSelected(delta: Angle) {
        val id = selected ?: return
        edit(layout.update(id) { it.copy(rotation = it.rotation + delta) })
    }

    private fun dropStaleSelection() {
        if (selected != null && layout.part(selected!!) == null) selected = null
    }

    companion object {
        const val MIN_ZOOM = 0.05
        const val MAX_ZOOM = 50.0
        val ROTATE_SNAP: Angle = Angle.deg(15)
        /** 회전 핸들이 부품 위쪽 변에서 떨어진 거리(px). */
        const val HANDLE_GAP_PX = 28f
        const val HANDLE_RADIUS_PX = 7f
    }
}
