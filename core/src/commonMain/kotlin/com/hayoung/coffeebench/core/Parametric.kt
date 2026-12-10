package com.hayoung.coffeebench.core

import kotlin.math.round

/** 부품 속성(PartSpec.props)의 키. 3·4단계 검사가 읽는다. */
object Props {
    /** 이 부품을 만든 라이브러리 항목 id. */
    const val TEMPLATE = "template"
    /** 규격값: "param.<키>" */
    const val PARAM_PREFIX = "param."
    /** 판자 재질 id ([Materials]) */
    const val MATERIAL = "material"
    /** LED 순방향 전압(V) */
    const val LED_VF = "led.vf"
    /** LED 색 이름 */
    const val LED_COLOR = "led.color"
    /** 저항값(Ω) */
    const val RESISTANCE = "resistance.ohm"
    /** 전선 굵기(AWG) */
    const val WIRE_AWG = "wire.awg"
    /** 스위치·버튼 등 상태가 있는 부품의 현재 상태 id */
    const val STATE = "state"
    /** 듀폰 점퍼 양 끝 형식(수-수 등) */
    const val JUMPER_ENDS = "jumper.ends"

    /** 사람이 읽는 이름. 모르는 키는 그대로. */
    fun label(key: String): String = when (key) {
        MATERIAL -> "재질"
        LED_VF -> "순방향 전압 (V)"
        LED_COLOR -> "LED 색"
        RESISTANCE -> "저항 (Ω)"
        WIRE_AWG -> "굵기 (AWG)"
        JUMPER_ENDS -> "양 끝"
        STATE -> "상태"
        else -> key
    }
}

/** 규격 입력칸 정의. */
sealed interface ParamDef {
    val key: String
    val label: String
    val default: String

    /** 올바른 입력이면 정규화한 문자열, 아니면 null. */
    fun normalize(text: String): String?

    /** 정수(개수, 칸 수 등). */
    data class IntParam(override val key: String, override val label: String, val range: IntRange, val defaultValue: Int) : ParamDef {
        override val default = defaultValue.toString()
        override fun normalize(text: String) = text.trim().toIntOrNull()?.takeIf { it in range }?.toString()
    }

    /** 실수 값(mm 등). 0.01 단위로 반올림한다. */
    data class NumberParam(
        override val key: String,
        override val label: String,
        val min: Double,
        val max: Double,
        val defaultValue: Double,
        /** 입력칸 옆 추천값(선택). */
        val suggestions: List<String> = emptyList(),
        /** 기본 해석기 대신 쓸 해석기(예: 저항값 "4.7k"). */
        val parser: ((String) -> Double?)? = null,
    ) : ParamDef {
        override val default = fmtNumber(defaultValue)
        override fun normalize(text: String): String? {
            val v = (parser ?: { t: String -> t.trim().replace(',', '.').toDoubleOrNull() })(text) ?: return null
            if (!v.isFinite() || v < min || v > max) return null
            return fmtNumber(v)
        }
    }

    /** 목록에서 하나 고르기. */
    data class ChoiceParam(override val key: String, override val label: String, val options: List<Choice>, val defaultId: String) : ParamDef {
        override val default = defaultId
        override fun normalize(text: String) = options.firstOrNull { it.id == text }?.id
    }

    data class Choice(val id: String, val label: String)
}

/** 규격값 모음(정규화된 문자열). */
data class ParamValues(val raw: Map<String, String>) {
    fun int(key: String) = raw.getValue(key).toInt()
    fun number(key: String) = raw.getValue(key).toDouble()
    fun choice(key: String) = raw.getValue(key)

    companion object {
        fun defaults(defs: List<ParamDef>) = ParamValues(defs.associate { it.key to it.default })

        /** 부품 속성에 남은 규격값을 읽는다. 없거나 잘못된 값은 기본값으로. */
        fun fromProps(defs: List<ParamDef>, props: Map<String, String>) = ParamValues(
            defs.associate { d -> d.key to (props[Props.PARAM_PREFIX + d.key]?.let(d::normalize) ?: d.default) },
        )
    }
}

/**
 * 놓을 때 규격을 물어서 정의를 만드는 부품. [build]는 기본 정의와 규격값으로 최종 정의를 만든다.
 */
class Parametric(val params: List<ParamDef>, val build: (base: PartSpec, values: ParamValues) -> PartSpec)

/** 소수 둘째 자리까지, 불필요한 0 없이. */
fun fmtNumber(v: Double): String {
    val r = round(v * 100) / 100
    return if (r == round(r)) r.toLong().toString() else r.toString()
}

/** 판자 재질. 밀도로 무게를 계산한다. */
data class Material(val id: String, val label: String, val densityGPerCm3: Double, val color: Rgb)

object Materials {
    val all: List<Material> = listOf(
        Material("plywood", "합판", 0.60, Rgb(0xD7B98E)),
        Material("mdf", "MDF", 0.75, Rgb(0xA9825A)),
        Material("pine", "원목(소나무)", 0.50, Rgb(0xE3C08D)),
        Material("acrylic", "아크릴", 1.19, Rgb(0xBFE3F0)),
        Material("foamex", "포맥스(PVC 폼)", 0.55, Rgb(0xF2F2F2)),
        Material("pla", "PLA(3D 프린트, 채움 100%)", 1.24, Rgb(0xE0E0E0)),
        Material("aluminium", "알루미늄", 2.70, Rgb(0xB0B7BF)),
        Material("cardboard", "골판지", 0.15, Rgb(0xC49A6C)),
        Material("foamboard", "폼보드", 0.10, Rgb(0xFAFAFA)),
        Material("pp-corrugated", "PP 골판(단프라)", 0.17, Rgb(0xE8EEF3)),
    )

    fun byId(id: String): Material? = all.firstOrNull { it.id == id }

    /** 상자 부피 × 밀도. */
    fun weightOf(size: Size3, m: Material): Weight {
        val cm3 = size.w.mm * size.h.mm * size.d.mm / 1000.0
        return Weight.g(cm3 * m.densityGPerCm3)
    }

    /** 재질이 지정된 정의면 치수에 맞게 무게를 다시 계산한다. */
    fun recalc(spec: PartSpec): PartSpec {
        val m = spec.props[Props.MATERIAL]?.let(::byId) ?: return spec
        return spec.copy(weight = weightOf(spec.size, m))
    }
}

/** 저항값 표기: 220, 4.7k, 4k7, 1M, 2.2MΩ 등. */
object Ohms {
    /** E12 표준값(10Ω~1MΩ). */
    val e12: List<Double> = buildList {
        val base = listOf(1.0, 1.2, 1.5, 1.8, 2.2, 2.7, 3.3, 3.9, 4.7, 5.6, 6.8, 8.2)
        for (decade in listOf(10.0, 100.0, 1_000.0, 10_000.0, 100_000.0)) base.forEach { add(round(it * decade * 100) / 100) }
        add(1_000_000.0)
    }

    fun parse(text: String): Double? {
        val t = text.trim().replace("Ω", "").replace("ohm", "", ignoreCase = true).replace(',', '.').trim()
        if (t.isEmpty()) return null
        // 소문자 m은 밀리와 헷갈리므로 받지 않는다.
        val mult = mapOf('r' to 1.0, 'R' to 1.0, 'k' to 1e3, 'K' to 1e3, 'M' to 1e6)
        val idx = t.indexOfFirst { it in mult }
        if (idx < 0) return t.toDoubleOrNull()
        if (t.count { it in mult } > 1) return null
        val whole = t.substring(0, idx)
        val frac = t.substring(idx + 1)
        // "4k7" 형식에서는 단위 문자가 소수점 역할을 한다.
        val number = when {
            frac.isEmpty() -> whole
            whole.isEmpty() || '.' in whole -> return null
            else -> "$whole.$frac"
        }
        return number.toDoubleOrNull()?.takeIf { it >= 0 }?.times(mult.getValue(t[idx]))
    }

    fun format(ohm: Double): String = when {
        ohm >= 1e6 -> fmtNumber(ohm / 1e6) + "MΩ"
        ohm >= 1e3 -> fmtNumber(ohm / 1e3) + "kΩ"
        else -> fmtNumber(ohm) + "Ω"
    }
}
