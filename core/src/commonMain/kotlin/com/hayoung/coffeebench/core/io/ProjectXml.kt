package com.hayoung.coffeebench.core.io

import com.hayoung.coffeebench.core.Angle
import com.hayoung.coffeebench.core.Bridge
import com.hayoung.coffeebench.core.ConnId
import com.hayoung.coffeebench.core.Connection
import com.hayoung.coffeebench.core.Electrical
import com.hayoung.coffeebench.core.Joint
import com.hayoung.coffeebench.core.Medium
import com.hayoung.coffeebench.core.ParamDef
import com.hayoung.coffeebench.core.PartStates
import com.hayoung.coffeebench.core.PinDef
import com.hayoung.coffeebench.core.PinRef
import com.hayoung.coffeebench.core.PinRole
import com.hayoung.coffeebench.core.fmtNumber
import com.hayoung.coffeebench.core.Group
import com.hayoung.coffeebench.core.GroupId
import com.hayoung.coffeebench.core.Layout
import com.hayoung.coffeebench.core.Length
import com.hayoung.coffeebench.core.Library
import com.hayoung.coffeebench.core.LibraryItem
import com.hayoung.coffeebench.core.Part
import com.hayoung.coffeebench.core.PartId
import com.hayoung.coffeebench.core.PartSet
import com.hayoung.coffeebench.core.PartSpec
import com.hayoung.coffeebench.core.Point
import com.hayoung.coffeebench.core.Rgb
import com.hayoung.coffeebench.core.SetId
import com.hayoung.coffeebench.core.Size3
import com.hayoung.coffeebench.core.Weight
import kotlinx.serialization.Serializable
import nl.adaptivity.xmlutil.serialization.XML
import nl.adaptivity.xmlutil.serialization.XmlElement
import nl.adaptivity.xmlutil.serialization.XmlSerialName
import nl.adaptivity.xmlutil.XmlDeclMode
import nl.adaptivity.xmlutil.core.XmlVersion
import nl.adaptivity.xmlutil.xmlStreaming
import kotlin.math.abs
import kotlin.math.round

/**
 * 프로젝트(.cbx)와 개인 라이브러리(library.xml)의 XML 형식.
 *
 * 값은 사람이 읽고 고치기 쉽게 mm·g·° 소수로 적는다(길이·무게 소수 둘째 자리, 각도 소수 둘째 자리).
 * 읽을 때 내부 정수 단위로 반올림한다. 모르는 요소·속성은 무시해 이후 버전 파일도 최대한 연다.
 */
object ProjectXml {
    const val FORMAT_VERSION = 1

    // 버전이 고정된 기본 설정을 써서 라이브러리 업데이트로 파일 형식이 바뀌지 않게 한다.
    private val xml = XML.recommended_1_0 {
        recommended_1_0_0 { ignoreUnknownChildren() }
        // 정책 설정 뒤에 둬야 덮어써지지 않는다.
        xmlVersion = XmlVersion.XML10
        xmlDeclMode = XmlDeclMode.Charset
        indentString = "  "
    }

    fun encode(layout: Layout): String = xml.encodeToString(ProjectDto.serializer(), layout.toDto())

    /** @throws ProjectFormatException 형식이 맞지 않을 때 */
    fun decode(text: String): Layout = wrap {
        xml.decodeFromReader(ProjectDto.serializer(), xmlStreaming.newGenericReader(text)).toModel()
    }

    fun encodeLibrary(library: Library): String = xml.encodeToString(LibraryDto.serializer(), library.toDto())

    /** 개인 항목과, 기본 부품의 최근 사용 시각을 돌려준다. */
    fun decodeLibrary(text: String): UserLibrary = wrap {
        xml.decodeFromReader(LibraryDto.serializer(), xmlStreaming.newGenericReader(text)).toModel()
    }

    private inline fun <T> wrap(block: () -> T): T = try {
        block()
    } catch (e: ProjectFormatException) {
        throw e
    } catch (e: Exception) {
        throw ProjectFormatException(e.message ?: e::class.simpleName ?: "알 수 없는 오류", e)
    }
}

class ProjectFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** 개인 라이브러리 파일 내용. */
data class UserLibrary(val items: List<LibraryItem>, val builtInLastUsed: Map<String, Long>)

// ---------- 숫자 표기 ----------

private fun fmt2(centi: Long): String {
    val sign = if (centi < 0) "-" else ""
    val a = abs(centi)
    return "$sign${a / 100}.${(a % 100).toString().padStart(2, '0')}"
}

private fun parseCenti(text: String, what: String): Long {
    val v = text.trim().toDoubleOrNull() ?: throw ProjectFormatException("$what 값이 숫자가 아닙니다: '$text'")
    if (!v.isFinite()) throw ProjectFormatException("$what 값이 올바르지 않습니다: '$text'")
    return round(v * 100).toLong()
}

private fun len(text: String, what: String) = Length(parseCenti(text, what))

// ---------- DTO ----------

@Serializable
@XmlSerialName("coffeebench")
private data class ProjectDto(
    val version: Int = ProjectXml.FORMAT_VERSION,
    val nextId: Long = 1,
    val sets: List<SetDto> = emptyList(),
    val groups: List<GroupDto> = emptyList(),
    val parts: List<PartDto> = emptyList(),
    val connections: List<ConnDto> = emptyList(),
    val netNames: List<NetNameDto> = emptyList(),
)

@Serializable
@XmlSerialName("set")
private data class SetDto(val id: Long, val name: String, val hidden: Boolean = false)

@Serializable
@XmlSerialName("group")
private data class GroupDto(val id: Long, val name: String, val parent: Long? = null)

@Serializable
@XmlSerialName("part")
private data class PartDto(
    val id: Long,
    /** 중심 x(mm) */
    val cx: String,
    /** 중심 y(mm) */
    val cy: String,
    /** 회전(°, 시계 방향) */
    val rotation: String = "0",
    val hidden: Boolean = false,
    val group: Long? = null,
    /** 공백으로 구분한 세트 id */
    val sets: String = "",
    val spec: SpecDto,
)

@Serializable
@XmlSerialName("spec")
private data class SpecDto(
    val name: String,
    /** 가로·세로·높이(mm) */
    val w: String,
    val h: String,
    val d: String,
    val color: String? = null,
    /** g */
    val weight: String? = null,
    val manufacturer: String = "",
    val url: String = "",
    @XmlElement(true) @XmlSerialName("tag") val tags: List<String> = emptyList(),
    @XmlElement(true) @XmlSerialName("notes") val notes: String = "",
    val props: List<PropDto> = emptyList(),
    val electrical: ElectricalDto? = null,
)

@Serializable
@XmlSerialName("electrical")
private data class ElectricalDto(
    val acceptsInserts: Boolean = false,
    val pins: List<PinDto> = emptyList(),
    val bridges: List<BridgeDto> = emptyList(),
    val states: StatesDto? = null,
)

/**
 * 핀. x·y는 부품 왼쪽 위(회전 전) 기준 mm. role: power-out(v) / power-in(min,max) / ground /
 * gpio(max,high) / signal-in(max,frac) / passive / led-anode / led-cathode.
 */
@Serializable
@XmlSerialName("pin")
private data class PinDto(
    val id: String,
    val name: String,
    val x: String,
    val y: String,
    val role: String,
    val v: String? = null,
    val min: String? = null,
    val max: String? = null,
    val high: String? = null,
    val frac: String? = null,
)

/** 내부 연결. pins는 공백 구분 핀 id. */
@Serializable
@XmlSerialName("bridge")
private data class BridgeDto(val pins: String, val whenState: String? = null)

@Serializable
@XmlSerialName("states")
private data class StatesDto(val label: String, val options: List<OptionDto> = emptyList())

@Serializable
@XmlSerialName("option")
private data class OptionDto(val id: String, val label: String)

/**
 * 연결. medium: dupont(length,ends) / solid / wire(awg) / direct. joint: plug / solder / solder-shrink(tubeDia,tubeLen).
 * waypoints: "x,y x,y …"(mm).
 */
@Serializable
@XmlSerialName("connection")
private data class ConnDto(
    val id: Long,
    val fromPart: Long,
    val fromPin: String,
    val toPart: Long,
    val toPin: String,
    val medium: String,
    val length: Int? = null,
    val ends: String? = null,
    val awg: Int? = null,
    val joint: String = "plug",
    val tubeDia: String? = null,
    val tubeLen: String? = null,
    val waypoints: String = "",
    val color: String = "#D32F2F",
)

@Serializable
@XmlSerialName("net")
private data class NetNameDto(val part: Long, val pin: String, val name: String)

/** 검사용 속성 하나(재질, LED 순방향 전압 등). */
@Serializable
@XmlSerialName("prop")
private data class PropDto(val key: String, val value: String)

@Serializable
@XmlSerialName("library")
private data class LibraryDto(
    val version: Int = ProjectXml.FORMAT_VERSION,
    val items: List<ItemDto> = emptyList(),
    val used: List<UsedDto> = emptyList(),
)

@Serializable
@XmlSerialName("item")
private data class ItemDto(val id: String, val lastUsed: Long? = null, val spec: SpecDto)

/** 기본 부품의 최근 사용 기록. */
@Serializable
@XmlSerialName("used")
private data class UsedDto(val id: String, val at: Long)

// ---------- 변환 ----------

private fun PartSpec.toDto() = SpecDto(
    name = name,
    w = fmt2(size.w.centiMm), h = fmt2(size.h.centiMm), d = fmt2(size.d.centiMm),
    color = color?.hex,
    weight = weight?.let { fmt2(it.centiGram) },
    manufacturer = manufacturer, url = url, tags = tags, notes = notes,
    props = props.entries.sortedBy { it.key }.map { PropDto(it.key, it.value) },
    electrical = electrical.takeIf { it != Electrical.NONE }?.toDto(),
)

private fun SpecDto.toModel() = PartSpec(
    name = name,
    size = Size3(len(w, "가로"), len(h, "세로"), len(d, "높이")),
    tags = tags.map { it.trim() }.filter { it.isNotEmpty() },
    color = color?.let { Rgb.parse(it) ?: throw ProjectFormatException("색 값이 올바르지 않습니다: '$it'") },
    weight = weight?.let { Weight(parseCenti(it, "무게")) },
    manufacturer = manufacturer, url = url, notes = notes,
    props = props.associate { it.key to it.value },
    electrical = electrical?.toModel() ?: Electrical.NONE,
)

private fun Layout.toDto() = ProjectDto(
    nextId = nextId,
    sets = sets.map { SetDto(it.id.value, it.name, it.hidden) },
    groups = groups.map { GroupDto(it.id.value, it.name, it.parent?.value) },
    parts = parts.map { p ->
        PartDto(
            id = p.id.value,
            cx = fmt2(p.center.x.centiMm), cy = fmt2(p.center.y.centiMm),
            rotation = fmt2(p.rotation.centiDeg.toLong()),
            hidden = p.hidden,
            group = p.group?.value,
            sets = p.sets.map { it.value }.sorted().joinToString(" "),
            spec = p.spec.toDto(),
        )
    },
    connections = connections.map { it.toDto() },
    netNames = netNames.entries.sortedWith(compareBy({ it.key.part.value }, { it.key.pin })).map { NetNameDto(it.key.part.value, it.key.pin, it.value) },
)

private fun ProjectDto.toModel(): Layout {
    if (version > ProjectXml.FORMAT_VERSION) {
        // 더 새로운 형식: 아는 부분만 읽는다.
    }
    val setIds = sets.map { it.id }.toSet()
    val groupIds = groups.map { it.id }.toSet()
    val layout = Layout(
        sets = sets.map { PartSet(SetId(it.id), it.name, it.hidden) },
        groups = groups.map { g -> Group(GroupId(g.id), g.name, g.parent?.takeIf { it in groupIds }?.let(::GroupId)) },
        parts = parts.map { p ->
            Part(
                id = PartId(p.id),
                spec = p.spec.toModel(),
                center = Point(len(p.cx, "중심 x"), len(p.cy, "중심 y")),
                rotation = Angle.of(parseCenti(p.rotation, "회전").toInt()),
                hidden = p.hidden,
                group = p.group?.takeIf { it in groupIds }?.let(::GroupId),
                sets = p.sets.split(' ').mapNotNull { it.trim().toLongOrNull() }.filter { it in setIds }.map(::SetId).toSet(),
            )
        },
    )
    val partIds = parts.map { it.id }.toSet()
    val maxId = (parts.map { it.id } + groups.map { it.id } + sets.map { it.id } + connections.map { it.id }).maxOrNull() ?: 0
    return layout.copy(
        nextId = maxOf(nextId, maxId + 1),
        // 없는 부품을 가리키는 연결·넷 이름은 버린다.
        connections = connections.filter { it.fromPart in partIds && it.toPart in partIds }.map { it.toModel() },
        netNames = netNames.filter { it.part in partIds }.associate { PinRef(PartId(it.part), it.pin) to it.name },
    )
}

private fun Library.toDto() = LibraryDto(
    items = userItems.map { ItemDto(it.id, it.lastUsed, it.spec.toDto()) },
    used = items.filter { it.builtIn && it.lastUsed != null }.map { UsedDto(it.id, it.lastUsed!!) },
)

private fun LibraryDto.toModel() = UserLibrary(
    items = items.map { LibraryItem(it.id, it.spec.toModel(), builtIn = false, lastUsed = it.lastUsed) },
    builtInLastUsed = used.associate { it.id to it.at },
)

// ---------- 전기 ----------

private fun d(text: String?, what: String): Double =
    text?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: throw ProjectFormatException("$what 값이 올바르지 않습니다: '$text'")

private fun fmtD(v: Double) = fmtNumber(v)

private fun Electrical.toDto() = ElectricalDto(
    acceptsInserts = acceptsInserts,
    pins = pins.map { p ->
        val base = PinDto(p.id, p.name, fmt2(p.x.centiMm), fmt2(p.y.centiMm), "passive")
        when (val r = p.role) {
            is PinRole.PowerOut -> base.copy(role = "power-out", v = fmtD(r.volts))
            is PinRole.PowerIn -> base.copy(role = "power-in", min = fmtD(r.minV), max = fmtD(r.maxV))
            PinRole.Ground -> base.copy(role = "ground")
            is PinRole.Gpio -> base.copy(role = "gpio", max = fmtD(r.maxV), high = fmtD(r.highV))
            is PinRole.SignalIn -> base.copy(role = "signal-in", max = fmtD(r.maxV), frac = fmtD(r.minHighFraction))
            PinRole.Passive -> base
            PinRole.LedAnode -> base.copy(role = "led-anode")
            PinRole.LedCathode -> base.copy(role = "led-cathode")
        }
    },
    bridges = bridges.map { BridgeDto(it.pins.joinToString(" "), it.whenState) },
    states = states?.let { st -> StatesDto(st.label, st.options.map { OptionDto(it.id, it.label) }) },
)

private fun ElectricalDto.toModel() = Electrical(
    acceptsInserts = acceptsInserts,
    pins = pins.map { p ->
        val role = when (p.role) {
            "power-out" -> PinRole.PowerOut(d(p.v, "전원 전압"))
            "power-in" -> PinRole.PowerIn(d(p.min, "최소 전압"), d(p.max, "최대 전압"))
            "ground" -> PinRole.Ground
            "gpio" -> PinRole.Gpio(d(p.max, "최대 전압"), d(p.high, "출력 전압"))
            "signal-in" -> PinRole.SignalIn(d(p.max, "최대 전압"), p.frac?.let { d(it, "비율") } ?: 0.7)
            "led-anode" -> PinRole.LedAnode
            "led-cathode" -> PinRole.LedCathode
            else -> PinRole.Passive
        }
        PinDef(p.id, p.name, len(p.x, "핀 x"), len(p.y, "핀 y"), role)
    },
    bridges = bridges.map { b -> Bridge(b.pins.split(' ').filter { it.isNotBlank() }, b.whenState) },
    states = states?.let { st -> PartStates(st.label, st.options.map { ParamDef.Choice(it.id, it.label) }) },
)

private fun Connection.toDto(): ConnDto {
    val base = ConnDto(
        id = id.value, fromPart = from.part.value, fromPin = from.pin, toPart = to.part.value, toPin = to.pin,
        medium = "direct", color = color.hex,
        waypoints = waypoints.joinToString(" ") { "${fmt2(it.x.centiMm)},${fmt2(it.y.centiMm)}" },
    )
    val withMedium = when (val m = medium) {
        is Medium.Dupont -> base.copy(medium = "dupont", length = m.lengthMm, ends = m.ends)
        Medium.SolidJumper -> base.copy(medium = "solid")
        is Medium.Wire -> base.copy(medium = "wire", awg = m.awg)
        Medium.Direct -> base
    }
    return when (val j = joint) {
        Joint.Plug -> withMedium.copy(joint = "plug")
        Joint.Solder -> withMedium.copy(joint = "solder")
        is Joint.SolderHeatShrink -> withMedium.copy(joint = "solder-shrink", tubeDia = fmtD(j.tubeDiaMm), tubeLen = fmtD(j.tubeLenMm))
    }
}

private fun ConnDto.toModel(): Connection {
    val medium = when (medium) {
        "dupont" -> Medium.Dupont(length ?: 200, ends ?: "mm")
        "solid" -> Medium.SolidJumper
        "wire" -> Medium.Wire(awg ?: 24)
        else -> Medium.Direct
    }
    val joint = when (joint) {
        "solder" -> Joint.Solder
        "solder-shrink" -> Joint.SolderHeatShrink(d(tubeDia, "튜브 지름"), d(tubeLen, "튜브 길이"))
        else -> Joint.Plug
    }
    val wps = waypoints.split(' ').filter { it.isNotBlank() }.map { pair ->
        val (x, y) = pair.split(',').also { if (it.size != 2) throw ProjectFormatException("꺾임점 값이 올바르지 않습니다: '$pair'") }
        Point(len(x, "꺾임점 x"), len(y, "꺾임점 y"))
    }
    return Connection(
        ConnId(id), PinRef(PartId(fromPart), fromPin), PinRef(PartId(toPart), toPin), medium, joint, wps,
        Rgb.parse(color) ?: throw ProjectFormatException("색 값이 올바르지 않습니다: '$color'"),
    )
}
