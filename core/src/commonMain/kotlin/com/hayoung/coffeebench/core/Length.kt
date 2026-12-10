package com.hayoung.coffeebench.core

import kotlin.math.abs
import kotlin.math.round

/**
 * 길이. 0.01mm 단위 정수로 저장해 부동소수 오차를 피한다.
 */
@JvmInline
value class Length(val centiMm: Long) : Comparable<Length> {
    val mm: Double get() = centiMm / 100.0

    operator fun plus(other: Length) = Length(centiMm + other.centiMm)
    operator fun minus(other: Length) = Length(centiMm - other.centiMm)
    operator fun times(factor: Int) = Length(centiMm * factor)
    operator fun div(divisor: Int) = Length(centiMm / divisor)
    operator fun unaryMinus() = Length(-centiMm)
    override fun compareTo(other: Length) = centiMm.compareTo(other.centiMm)

    /** 가장 가까운 [step]의 배수로 맞춘다. 정확히 중간이면 양의 방향. */
    fun snap(step: Length): Length {
        require(step.centiMm > 0) { "step must be positive" }
        val s = step.centiMm
        return Length((centiMm + s / 2).floorDiv(s) * s)
    }

    override fun toString(): String {
        val sign = if (centiMm < 0) "-" else ""
        val a = abs(centiMm)
        return "$sign${a / 100}.${(a % 100).toString().padStart(2, '0')}mm"
    }

    companion object {
        val ZERO = Length(0)
        fun mm(whole: Int) = Length(whole * 100L)
        /** 소수 mm 입력을 0.01mm로 반올림한다. */
        fun mm(value: Double) = Length(round(value * 100).toLong())
    }
}
