package com.hayoung.coffeebench.core

import kotlin.math.PI
import kotlin.math.round

/**
 * 각도. 0.01° 단위 정수로 저장하고 항상 [0, 360°) 범위로 정규화한다.
 * 화면 좌표계(y 아래쪽)에서 양수는 시계 방향.
 */
@JvmInline
value class Angle private constructor(val centiDeg: Int) {
    val degrees: Double get() = centiDeg / 100.0
    val radians: Double get() = degrees * PI / 180.0

    operator fun plus(other: Angle) = of(centiDeg + other.centiDeg)
    operator fun minus(other: Angle) = of(centiDeg - other.centiDeg)

    /** 가장 가까운 [step]의 배수로 맞춘다. */
    fun snap(step: Angle): Angle {
        val s = step.centiDeg
        return of(((centiDeg + s / 2).floorDiv(s)) * s)
    }

    override fun toString(): String {
        val whole = centiDeg / 100
        val frac = centiDeg % 100
        return if (frac == 0) "$whole°" else "$whole.${frac.toString().padStart(2, '0').trimEnd('0')}°"
    }

    companion object {
        private const val FULL = 36000
        val ZERO = Angle(0)

        fun of(centiDeg: Int) = Angle(((centiDeg % FULL) + FULL) % FULL)
        fun deg(value: Int) = of(value * 100)
        fun deg(value: Double) = of(round(value * 100).toInt())
        fun rad(value: Double) = deg(value * 180.0 / PI)
    }
}
