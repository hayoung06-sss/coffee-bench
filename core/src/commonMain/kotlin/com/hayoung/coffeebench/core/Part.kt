package com.hayoung.coffeebench.core

import kotlin.math.abs
import kotlin.math.round

@JvmInline
value class PartId(val value: Long)

/** 상자의 크기. w = 가로(x), h = 세로(y), d = 높이(z). */
data class Size3(val w: Length, val h: Length, val d: Length) {
    companion object {
        fun mm(w: Double, h: Double, d: Double) = Size3(Length.mm(w), Length.mm(h), Length.mm(d))
    }
}

/** 무게. 0.01g 단위 정수. */
@JvmInline
value class Weight(val centiGram: Long) : Comparable<Weight> {
    val grams: Double get() = centiGram / 100.0
    operator fun plus(o: Weight) = Weight(centiGram + o.centiGram)
    override fun compareTo(other: Weight) = centiGram.compareTo(other.centiGram)
    override fun toString() = "${centiGram / 100}.${(abs(centiGram) % 100).toString().padStart(2, '0')}g"

    companion object {
        fun g(value: Double) = Weight(round(value * 100).toLong())
    }
}

/** 색. 0xRRGGBB. */
@JvmInline
value class Rgb(val value: Int) {
    val hex: String get() = "#" + (value and 0xFFFFFF).toString(16).padStart(6, '0').uppercase()

    companion object {
        fun parse(text: String): Rgb? {
            val t = text.trim().removePrefix("#")
            if (t.length != 6) return null
            return t.toIntOrNull(16)?.let(::Rgb)
        }
    }
}

/**
 * 부품의 정의: 이름, 치수, 부가 정보. 라이브러리 항목과 작업대 부품이 같은 형태를 쓴다.
 * 작업대에 놓을 때 라이브러리에서 복사되며, 이후 서로 영향을 주지 않는다.
 */
data class PartSpec(
    val name: String,
    val size: Size3,
    val tags: List<String> = emptyList(),
    val color: Rgb? = null,
    val weight: Weight? = null,
    val manufacturer: String = "",
    val url: String = "",
    val notes: String = "",
    /** 검사용 속성(재질, LED 순방향 전압, 저항값 등). 키는 [Props]. */
    val props: Map<String, String> = emptyMap(),
    /** 핀·내부 연결·상태. 핀이 없으면 연결·검사 대상이 아니다. */
    val electrical: Electrical = Electrical.NONE,
)

/**
 * 작업대 위의 상자 모양 부품. 위치는 위에서 본 중심점, 회전은 중심 기준 z축 회전.
 *
 * @param group 속한 묶음(계층). 부품은 묶음 하나에만 속한다.
 * @param sets 속한 세트들(여러 개 가능).
 * @param hidden 화면에서만 숨긴다. 검사에는 포함된다.
 */
data class Part(
    val id: PartId,
    val spec: PartSpec,
    val center: Point,
    val rotation: Angle = Angle.ZERO,
    val hidden: Boolean = false,
    val group: GroupId? = null,
    val sets: Set<SetId> = emptySet(),
) {
    val name: String get() = spec.name
    val size: Size3 get() = spec.size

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

    /** 부품 자신의 왼쪽 위 꼭짓점(회전을 따라 돈다). 인스펙터의 위치 기준. */
    fun topLeft(): Point {
        val v = center.vec + Vec2(-size.w.mm / 2, -size.h.mm / 2).rotated(rotation)
        return Point.mm(v.x, v.y)
    }

    /** 자신의 왼쪽 위 꼭짓점이 [p]에 오도록 옮긴다. */
    fun withTopLeft(p: Point): Part = translate(p - topLeft())

    fun translate(d: Point): Part = copy(center = center + d)

    /** [pivot]을 중심으로 [delta]만큼 돌린다. 부품 자체 방향도 같이 돈다. */
    fun rotateAround(pivot: Vec2, delta: Angle): Part {
        val c = pivot + (center.vec - pivot).rotated(delta)
        return copy(center = Point.mm(c.x, c.y), rotation = rotation + delta)
    }

    /** 정의를 통째로 바꾸되(규격 다시 고르기) 왼쪽 위 꼭짓점은 그대로 둔다. */
    fun withSpec(newSpec: PartSpec): Part {
        val tl = topLeft()
        return copy(spec = newSpec).withTopLeft(tl)
    }

    /** 치수를 바꾸되 왼쪽 위 꼭짓점은 그대로 둔다. 재질이 있으면 무게도 다시 계산한다. */
    fun withSize(size: Size3): Part {
        val tl = topLeft()
        return copy(spec = Materials.recalc(spec.copy(size = size))).withTopLeft(tl)
    }
}

/** 경계 상자의 왼쪽 위가 [step] 격자에 오도록 옮길 양. */
fun snapOffset(bounds: Bounds, step: Length): Point {
    val minX = Length.mm(bounds.minX)
    val minY = Length.mm(bounds.minY)
    return Point(minX.snap(step) - minX, minY.snap(step) - minY)
}
