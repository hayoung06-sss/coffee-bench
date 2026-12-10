package com.hayoung.coffeebench.core

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** 작업대 위의 한 점. x는 가로(오른쪽 +), y는 세로(아래쪽 +). */
data class Point(val x: Length, val y: Length) {
    operator fun plus(o: Point) = Point(x + o.x, y + o.y)
    operator fun minus(o: Point) = Point(x - o.x, y - o.y)

    companion object {
        val ORIGIN = Point(Length.ZERO, Length.ZERO)
        fun mm(x: Double, y: Double) = Point(Length.mm(x), Length.mm(y))
    }
}

/** 계산용 실수 벡터(mm). 저장에는 쓰지 않는다. */
data class Vec2(val x: Double, val y: Double) {
    operator fun plus(o: Vec2) = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2) = Vec2(x - o.x, y - o.y)
    operator fun times(k: Double) = Vec2(x * k, y * k)
    infix fun dot(o: Vec2) = x * o.x + y * o.y

    fun rotated(angle: Angle): Vec2 {
        val c = cos(angle.radians)
        val s = sin(angle.radians)
        return Vec2(x * c - y * s, x * s + y * c)
    }
}

val Point.vec: Vec2 get() = Vec2(x.mm, y.mm)

/** 축 정렬 경계 상자(mm). */
data class Bounds(val minX: Double, val minY: Double, val maxX: Double, val maxY: Double) {
    fun union(o: Bounds) = Bounds(minOf(minX, o.minX), minOf(minY, o.minY), maxOf(maxX, o.maxX), maxOf(maxY, o.maxY))
    val center: Vec2 get() = Vec2((minX + maxX) / 2, (minY + maxY) / 2)

    fun intersects(o: Bounds) = minX < o.maxX && o.minX < maxX && minY < o.maxY && o.minY < maxY

    companion object {
        fun of(points: List<Vec2>) = Bounds(
            points.minOf { it.x }, points.minOf { it.y },
            points.maxOf { it.x }, points.maxOf { it.y },
        )
    }
}

/**
 * 볼록 다각형 두 개가 넓이를 가지고 겹치는지 분리축 정리로 판정한다.
 * 변이 맞닿기만 한 경우([epsilonMm] 이내)는 겹침이 아니다.
 */
fun convexPolygonsOverlap(a: List<Vec2>, b: List<Vec2>, epsilonMm: Double = 1e-6): Boolean {
    for (poly in listOf(a, b)) {
        for (i in poly.indices) {
            val p = poly[i]
            val q = poly[(i + 1) % poly.size]
            val edge = q - p
            val len = sqrt(edge dot edge)
            if (len == 0.0) continue
            val axis = Vec2(-edge.y / len, edge.x / len)
            val (aMin, aMax) = project(a, axis)
            val (bMin, bMax) = project(b, axis)
            if (aMax - bMin <= epsilonMm || bMax - aMin <= epsilonMm) return false
        }
    }
    return true
}

/**
 * 볼록 다각형 두 개가 닿거나 겹치는지 판정한다. 맞닿기만 해도 true(포함 판정).
 * 점이나 선분으로 줄어든 다각형(넓이 0의 사각형 선택 영역)도 다룬다.
 */
fun convexPolygonsTouch(a: List<Vec2>, b: List<Vec2>, epsilonMm: Double = 1e-9): Boolean {
    for (poly in listOf(a, b)) {
        for (i in poly.indices) {
            val p = poly[i]
            val q = poly[(i + 1) % poly.size]
            val edge = q - p
            val len = sqrt(edge dot edge)
            if (len == 0.0) continue
            val axis = Vec2(-edge.y / len, edge.x / len)
            val (aMin, aMax) = project(a, axis)
            val (bMin, bMax) = project(b, axis)
            if (aMax < bMin - epsilonMm || bMax < aMin - epsilonMm) return false
        }
    }
    // 두 다각형이 모두 넓이가 0이면 위 축이 부족할 수 있으므로 x·y 축도 확인한다.
    for (axis in listOf(Vec2(1.0, 0.0), Vec2(0.0, 1.0))) {
        val (aMin, aMax) = project(a, axis)
        val (bMin, bMax) = project(b, axis)
        if (aMax < bMin - epsilonMm || bMax < aMin - epsilonMm) return false
    }
    return true
}

private fun project(poly: List<Vec2>, axis: Vec2): Pair<Double, Double> {
    var lo = Double.POSITIVE_INFINITY
    var hi = Double.NEGATIVE_INFINITY
    for (p in poly) {
        val d = p dot axis
        if (d < lo) lo = d
        if (d > hi) hi = d
    }
    return lo to hi
}
