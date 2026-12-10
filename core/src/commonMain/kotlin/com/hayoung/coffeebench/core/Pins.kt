package com.hayoung.coffeebench.core

/**
 * 핀의 전기적 역할. 전압은 V.
 *
 * - [PowerOut]: 전원을 내보내는 핀(배터리 +, 보드의 3V3 출력, 승압 모듈 출력).
 * - [PowerIn]: 전원을 받는 핀. 허용 범위를 벗어나면 경고.
 * - [Ground]: GND.
 * - [Gpio]: 마이크로컨트롤러 입출력. [maxV]를 넘으면 오류. 출력이면 [highV]로 구동한다.
 * - [SignalIn]: 디지털 입력 신호(예: WS2812B DIN). [minHighFraction] × 같은 부품의 전원 전압보다 낮게 구동되면 경고.
 * - [Passive]: 방향 없는 단자(저항, 스위치, 브레드보드 구멍, 부저).
 * - [LedAnode], [LedCathode]: LED 단자.
 */
sealed interface PinRole {
    data class PowerOut(val volts: Double) : PinRole
    data class PowerIn(val minV: Double, val maxV: Double) : PinRole
    data object Ground : PinRole
    data class Gpio(val maxV: Double, val highV: Double) : PinRole
    data class SignalIn(val maxV: Double, val minHighFraction: Double = 0.7) : PinRole
    data object Passive : PinRole
    data object LedAnode : PinRole
    data object LedCathode : PinRole
}

/**
 * 부품의 핀. [x], [y]는 부품 자신의 왼쪽 위 꼭짓점(회전 전) 기준 위치(mm).
 */
data class PinDef(val id: String, val name: String, val x: Length, val y: Length, val role: PinRole)

/**
 * 부품 안에서 서로 이어진 핀 묶음(브레드보드 한 줄, 택트 스위치 양쪽 다리 등).
 * [whenState]가 있으면 부품 상태([Props.STATE])가 그 값일 때만 이어진다(스위치 위치 등).
 */
data class Bridge(val pins: List<String>, val whenState: String? = null)

/** 상태를 가진 부품(스위치, 버튼)의 상태 목록. 첫 값이 기본값. */
data class PartStates(val label: String, val options: List<ParamDef.Choice>)

/**
 * 부품의 전기적 정의. [PartSpec.electrical]에 담긴다. 핀이 없으면 연결·검사 대상이 아니다.
 */
data class Electrical(
    val pins: List<PinDef> = emptyList(),
    val bridges: List<Bridge> = emptyList(),
    val states: PartStates? = null,
    /**
     * 브레드보드처럼 다른 부품의 핀을 구멍에 꽂아 받는 부품이면 true.
     * 다른 부품의 핀이 이 부품의 핀 위치(허용 오차 안)에 놓이면 자동으로 이어진다.
     */
    val acceptsInserts: Boolean = false,
) {
    fun pin(id: String): PinDef? = pins.firstOrNull { it.id == id }

    /** 현재 상태에서 이어진 핀 묶음. */
    fun activeBridges(state: String?): List<Bridge> =
        bridges.filter { it.whenState == null || it.whenState == (state ?: states?.options?.firstOrNull()?.id) }

    companion object {
        val NONE = Electrical()
    }
}

/** 작업대 위의 특정 핀. */
data class PinRef(val part: PartId, val pin: String)

/** 핀의 작업대 좌표(회전 반영). */
fun Part.pinPosition(pin: PinDef): Vec2 {
    val local = Vec2(pin.x.mm - size.w.mm / 2, pin.y.mm - size.h.mm / 2)
    return center.vec + local.rotated(rotation)
}

/** 부품의 현재 상태(스위치 위치 등). 없으면 기본 상태. */
val Part.state: String? get() = spec.props[Props.STATE] ?: spec.electrical.states?.options?.firstOrNull()?.id

/** 2.54mm 간격 핀 줄을 만드는 도우미. */
object PinRows {
    const val PITCH = 2.54

    /**
     * ([x0],[y0])에서 시작해 ([dx],[dy]) 방향으로 [names]만큼 핀을 놓는다(간격 2.54mm).
     * [idPrefix]가 있으면 id = prefix + 이름.
     */
    fun row(
        names: List<String>,
        x0: Double, y0: Double,
        dx: Double, dy: Double,
        role: (String) -> PinRole,
        idPrefix: String = "",
    ): List<PinDef> = names.mapIndexed { i, n ->
        PinDef(idPrefix + n, n, Length.mm(x0 + dx * PITCH * i), Length.mm(y0 + dy * PITCH * i), role(n))
    }
}
