package com.hayoung.coffeebench.core

import kotlin.math.abs

@JvmInline
value class PartId(val value: Long)

/** 상자의 크기. w = 가로(x), h = 세로(y), d = 높이(z). */
data class Size3(val w: Length, val h: Length, val d: Length) {
    companion object {
        fun mm(w: Double, h: Double, d: Double) = Size3(Length.mm(w), Length.mm(h), Length.mm(d))
    }
}

/**
 * 상자 모양 부품. 위치는 위에서 본 중심점, 회전은 중심을 기준으로 한 z축 회전.
 */
data class Part(
    val id: PartId,
    val name: String,
    val size: Size3,
    val center: Point,
    val rotation: Angle = Angle.ZERO,
) {
    /** 위에서 본 네 꼭짓점(mm). 회전 전 기준 좌상·우상·우하·좌하 순서. */
    fun footprint(): List<Vec2> {
        val hw = size.w.mm / 2
        val hh = size.h.mm / 2
        val c = center.vec
        return listOf(Vec2(-hw, -hh), Vec2(hw, -hh), Vec2(hw, hh), Vec2(-hw, hh))
            .map { c + it.rotated(rotation) }
    }

    fun bounds(): Bounds = Bounds.of(footprint())

    /** 작업대 좌표 [p]를 부품 기준(회전 전, 중심 원점) 좌표로 바꾼다. */
    fun toLocal(p: Vec2): Vec2 = (p - center.vec).rotated(Angle.ZERO - rotation)

    fun contains(p: Vec2): Boolean {
        val l = toLocal(p)
        return abs(l.x) <= size.w.mm / 2 && abs(l.y) <= size.h.mm / 2
    }

    fun overlaps(other: Part): Boolean =
        bounds().intersects(other.bounds()) && convexPolygonsOverlap(footprint(), other.footprint())

    /**
     * 경계 상자의 왼쪽 위 꼭짓점이 [step] 격자에 오도록 중심을 옮긴다.
     * 회전한 부품도 화면에 보이는 외곽이 격자에 맞는다.
     */
    fun snappedToGrid(step: Length): Part {
        val b = bounds()
        val minX = Length.mm(b.minX)
        val minY = Length.mm(b.minY)
        return copy(center = center + Point(minX.snap(step) - minX, minY.snap(step) - minY))
    }
}
