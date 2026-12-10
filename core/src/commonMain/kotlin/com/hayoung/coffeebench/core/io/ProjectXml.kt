package com.hayoung.coffeebench.core.io

import com.hayoung.coffeebench.core.Angle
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
)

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
)

private fun SpecDto.toModel() = PartSpec(
    name = name,
    size = Size3(len(w, "가로"), len(h, "세로"), len(d, "높이")),
    tags = tags.map { it.trim() }.filter { it.isNotEmpty() },
    color = color?.let { Rgb.parse(it) ?: throw ProjectFormatException("색 값이 올바르지 않습니다: '$it'") },
    weight = weight?.let { Weight(parseCenti(it, "무게")) },
    manufacturer = manufacturer, url = url, notes = notes,
    props = props.associate { it.key to it.value },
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
    val maxId = (parts.map { it.id } + groups.map { it.id } + sets.map { it.id }).maxOrNull() ?: 0
    return layout.copy(nextId = maxOf(nextId, maxId + 1))
}

private fun Library.toDto() = LibraryDto(
    items = userItems.map { ItemDto(it.id, it.lastUsed, it.spec.toDto()) },
    used = items.filter { it.builtIn && it.lastUsed != null }.map { UsedDto(it.id, it.lastUsed!!) },
)

private fun LibraryDto.toModel() = UserLibrary(
    items = items.map { LibraryItem(it.id, it.spec.toModel(), builtIn = false, lastUsed = it.lastUsed) },
    builtInLastUsed = used.associate { it.id to it.at },
)
