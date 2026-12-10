package com.hayoung.coffeebench.core

@JvmInline
value class ConnId(val value: Long)

/** 연결에 쓰는 선(또는 선 없이 다리끼리 직접 납땜). */
sealed interface Medium {
    /** 위에서 본 선의 굵기(mm). 충돌 판정의 띠 폭. */
    val widthMm: Double
    val label: String

    /** 듀폰 점퍼. [lengthMm]는 판매 규격 길이, [ends]는 "mm"·"mf"·"ff". */
    data class Dupont(val lengthMm: Int, val ends: String) : Medium {
        override val widthMm get() = 1.5
        override val label get() = "듀폰 점퍼 ${endsLabel(ends)} ${lengthMm / 10}cm"
    }

    /** 브레드보드용 단선 점퍼(22AWG). */
    data object SolidJumper : Medium {
        override val widthMm get() = 0.64
        override val label get() = "단선 점퍼"
    }

    data class Wire(val awg: Int) : Medium {
        override val widthMm get() = awgOuterDiameter(awg)
        override val label get() = "전선 ${awg}AWG"
    }

    /** 부품 다리끼리 직접 납땜(선 없음). */
    data object Direct : Medium {
        override val widthMm get() = 0.6
        override val label get() = "직접 연결"
    }

    companion object {
        fun endsLabel(ends: String) = when (ends) {
            "mm" -> "수-수"; "mf" -> "수-암"; "ff" -> "암-암"; else -> ends
        }

        /** 실리콘 피복 연선 바깥지름 대표값(mm). */
        fun awgOuterDiameter(awg: Int) = when (awg) {
            22 -> 1.6; 24 -> 1.4; 26 -> 1.2; 28 -> 1.0; 30 -> 0.5; else -> 1.4
        }

        val AWGS = listOf(22, 24, 26, 28, 30)
    }
}

/** 핀에 붙이는 방법. */
sealed interface Joint {
    val label: String
    /** 금속이 드러나 다른 도체에 닿을 수 있는지. */
    val exposed: Boolean

    /** 끼우기(듀폰 하우징, 브레드보드). */
    data object Plug : Joint {
        override val label get() = "끼우기"
        override val exposed get() = false
    }

    data object Solder : Joint {
        override val label get() = "납땜"
        override val exposed get() = true
    }

    data class SolderHeatShrink(val tubeDiaMm: Double, val tubeLenMm: Double) : Joint {
        override val label get() = "납땜+열수축 (Ø${fmtNumber(tubeDiaMm)} × ${fmtNumber(tubeLenMm)}mm)"
        override val exposed get() = false
    }

    companion object {
        val TUBE_DIAMETERS = listOf(1.5, 2.0, 3.0, 5.0)
    }
}

/**
 * 두 핀을 잇는 연결. [waypoints]는 작업대 좌표의 꺾임점(없으면 직선).
 * 납땜 끝에서 금속이 드러나는 반지름은 [EXPOSED_RADIUS_MM].
 */
data class Connection(
    val id: ConnId,
    val from: PinRef,
    val to: PinRef,
    val medium: Medium = Medium.Dupont(200, "mm"),
    val joint: Joint = Joint.Plug,
    val waypoints: List<Point> = emptyList(),
    val color: Rgb = Rgb(0xD32F2F),
) {
    fun touches(part: PartId) = from.part == part || to.part == part

    companion object {
        const val EXPOSED_RADIUS_MM = 1.0

        /** 선 종류에 맞는 기본 붙이는 방법. */
        fun defaultJoint(m: Medium): Joint = when (m) {
            is Medium.Dupont, Medium.SolidJumper -> Joint.Plug
            is Medium.Wire, Medium.Direct -> Joint.Solder
        }
    }
}

/** 핀 좌표를 이어 만든 연결 경로(mm). 끝 핀을 찾을 수 없으면 null. */
fun Layout.pathOf(c: Connection): List<Vec2>? {
    val a = pinWorld(c.from) ?: return null
    val b = pinWorld(c.to) ?: return null
    return listOf(a) + c.waypoints.map { it.vec } + b
}

fun Layout.pinWorld(ref: PinRef): Vec2? {
    val p = part(ref.part) ?: return null
    val pin = p.spec.electrical.pin(ref.pin) ?: return null
    return p.pinPosition(pin)
}

/** 경로 길이(mm). */
fun pathLength(path: List<Vec2>): Double =
    path.zipWithNext { a, b -> kotlin.math.sqrt((b - a) dot (b - a)) }.sum()
