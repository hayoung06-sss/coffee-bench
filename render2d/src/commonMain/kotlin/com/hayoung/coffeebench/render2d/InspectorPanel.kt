package com.hayoung.coffeebench.render2d

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hayoung.coffeebench.core.Angle
import com.hayoung.coffeebench.core.Length
import com.hayoung.coffeebench.core.Part
import com.hayoung.coffeebench.core.Library
import com.hayoung.coffeebench.core.Materials
import com.hayoung.coffeebench.core.ParamValues
import com.hayoung.coffeebench.core.PartSpec
import com.hayoung.coffeebench.core.Props
import com.hayoung.coffeebench.core.Point
import com.hayoung.coffeebench.core.Rgb
import com.hayoung.coffeebench.core.Weight

/** 색 선택지. 마지막 null은 기본색. */
private val Swatches: List<Rgb?> = listOf(
    Rgb(0x1565C0), Rgb(0x2E7D32), Rgb(0xF9A825), Rgb(0xE65100), Rgb(0xC62828),
    Rgb(0x6A1B9A), Rgb(0x546E7A), Rgb(0x212121), Rgb(0xBDBDBD), null,
)

internal fun Rgb.toColor() = Color(0xFF000000.toInt() or value)

/**
 * 오른쪽 인스펙터. 부품 하나를 고르면 모든 값을, 여럿을 고르면 공통 작업을 보여준다.
 * 위치는 부품 자신의 왼쪽 위 꼭짓점 기준(회전을 따라 돈다).
 */
@Composable
fun InspectorPanel(state: BenchState, library: Library, onSaveToLibrary: (PartSpec) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("인스펙터", style = MaterialTheme.typography.titleSmall)
        val single = state.singleSelected()
        val conn = state.selectedConnection?.let(state.layout::connection)
        when {
            conn != null -> ConnectionInspector(state, conn)
            single != null -> SinglePart(state, single, library, onSaveToLibrary)
            state.selection.isNotEmpty() -> MultiSelection(state)
            else -> Text("부품을 선택하세요.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SinglePart(state: BenchState, p: Part, library: Library, onSaveToLibrary: (PartSpec) -> Unit) {
    fun spec(t: (PartSpec) -> PartSpec) = state.updatePart(p.id) { it.copy(spec = t(it.spec)) }
    val tl = p.topLeft()

    TextCommitField("이름", p.name, { n -> if (n.isNotBlank()) spec { it.copy(name = n.trim()) } })
    SpecSection(state, p, library)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LengthField("X (mm)", tl.x, { x -> state.updatePart(p.id) { it.withTopLeft(Point(x, tl.y)) } }, Modifier.weight(1f))
        LengthField("Y (mm)", tl.y, { y -> state.updatePart(p.id) { it.withTopLeft(Point(tl.x, y)) } }, Modifier.weight(1f))
    }
    CommitField(
        "회전 (°)", p.rotation,
        format = { it.toString().removeSuffix("°") },
        parse = { t -> t.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }?.let(Angle::deg) },
        onCommit = { a -> state.updatePart(p.id) { it.rotateAround(it.center.let { c -> com.hayoung.coffeebench.core.Vec2(c.x.mm, c.y.mm) }, a - it.rotation) } },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LengthField("가로", p.size.w, { w -> state.updatePart(p.id) { it.withSize(it.size.copy(w = w)) } }, Modifier.weight(1f), min = 0.01)
        LengthField("세로", p.size.h, { h -> state.updatePart(p.id) { it.withSize(it.size.copy(h = h)) } }, Modifier.weight(1f), min = 0.01)
        LengthField("높이", p.size.d, { d -> state.updatePart(p.id) { it.withSize(it.size.copy(d = d)) } }, Modifier.weight(1f), min = 0.01)
    }
    OptionalField(
        "무게 (g, 비우면 없음)", p.spec.weight,
        format = { w -> w?.toString()?.removeSuffix("g") ?: "" },
        parse = { t -> if (t.isBlank()) null.toOptional() else parseMm(t)?.takeIf { it >= 0 }?.let { Weight.g(it).toOptional() } },
        onCommit = { w -> spec { it.copy(weight = w) } },
    )
    Text("색", style = MaterialTheme.typography.labelSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Swatches.forEach { c ->
            val selected = p.spec.color == c
            Box(
                Modifier
                    .size(20.dp)
                    .background(c?.toColor() ?: MaterialTheme.colorScheme.primaryContainer, CircleShape)
                    .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                    .clickable { spec { it.copy(color = c) } },
            )
        }
    }
    OptionalField(
        "색 (#RRGGBB)", p.spec.color,
        format = { it?.hex ?: "" },
        parse = { t -> if (t.isBlank()) null.toOptional() else Rgb.parse(t)?.toOptional() },
        onCommit = { c -> spec { it.copy(color = c) } },
    )
    CommitField(
        "태그 (쉼표로 구분)", p.spec.tags,
        format = { it.joinToString(", ") },
        parse = { t -> t.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct() },
        onCommit = { tags -> spec { it.copy(tags = tags) } },
    )
    TextCommitField("제조사·모델", p.spec.manufacturer, { m -> spec { it.copy(manufacturer = m.trim()) } })
    TextCommitField("링크", p.spec.url, { u -> spec { it.copy(url = u.trim()) } })
    TextCommitField("메모", p.spec.notes, { n -> spec { it.copy(notes = n) } }, singleLine = false)

    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(p.hidden, { h -> state.setHidden(setOf(p.id), h) })
        Text("숨기기 (검사에는 포함)", style = MaterialTheme.typography.bodySmall)
    }
    if (state.layout.sets.isNotEmpty()) {
        Text("세트", style = MaterialTheme.typography.labelSmall)
        state.layout.sets.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(s.id in p.sets, { m -> state.edit(state.layout.setMembership(setOf(p.id), s.id, m)) })
                Text(s.name, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    p.group?.let { g ->
        val path = (listOf(g) + state.layout.ancestorsOf(g)).reversed().mapNotNull { state.layout.group(it)?.name }
        Text("묶음: ${path.joinToString(" › ")}", style = MaterialTheme.typography.bodySmall)
    }
    PartElectricalSection(state, p)
    HorizontalDivider()
    OutlinedButton(onClick = { onSaveToLibrary(p.spec) }) { Text("라이브러리에 저장") }
}

@Composable
private fun MultiSelection(state: BenchState) {
    val parts = state.selectedParts()
    val b = state.selectionBounds() ?: return
    Text("${parts.size}개 선택", style = MaterialTheme.typography.bodyMedium)
    val tl = Point.mm(b.minX, b.minY)
    Text("선택 외곽의 왼쪽 위", style = MaterialTheme.typography.labelSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LengthField("X (mm)", tl.x, { x -> state.edit(state.layout.translate(state.selection, Point(x - tl.x, Length.ZERO))) }, Modifier.weight(1f))
        LengthField("Y (mm)", tl.y, { y -> state.edit(state.layout.translate(state.selection, Point(Length.ZERO, y - tl.y))) }, Modifier.weight(1f))
    }
    Text(
        "외곽 ${fmt(b.maxX - b.minX)} × ${fmt(b.maxY - b.minY)} mm" +
            (parts.mapNotNull { it.spec.weight }.takeIf { it.isNotEmpty() }?.let { ws -> " · 무게 합 ${ws.reduce { a, c -> a + c }}" } ?: ""),
        style = MaterialTheme.typography.bodySmall,
    )

    // 선택이 묶음 하나와 정확히 같으면 이름을 고칠 수 있다.
    val roots = parts.mapNotNull(state.layout::rootGroupOf).toSet()
    val exactGroup = roots.singleOrNull()?.takeIf { g -> state.layout.partsInGroup(g).map { it.id }.toSet() == state.selection }
    exactGroup?.let { g ->
        TextCommitField("묶음 이름", state.layout.group(g)!!.name, { n -> if (n.isNotBlank()) state.edit(state.layout.renameGroup(g, n.trim())) })
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = { state.groupSelected() }, enabled = state.canGroup) { Text("묶기") }
        TextButton(onClick = state::ungroupSelected, enabled = roots.isNotEmpty()) { Text("묶음 풀기") }
        TextButton(onClick = { state.setHidden(state.selection, true) }) { Text("숨기기") }
        TextButton(onClick = { state.setHidden(state.selection, false) }) { Text("보이기") }
    }
}

/** null도 올바른 값인 입력칸을 위해: parse가 "값 없음"과 "잘못된 입력"을 구분하게 한다. */
private class Optional<T>(val value: T)

private fun <T> T.toOptional() = Optional(this)

@Composable
private fun <T> OptionalField(
    label: String,
    value: T,
    format: (T) -> String,
    parse: (String) -> Optional<T>?,
    onCommit: (T) -> Unit,
) = CommitField<Optional<T>>(
    label, Optional(value),
    format = { format(it.value) },
    parse = parse,
    onCommit = { onCommit(it.value) },
)

/**
 * 규격으로 만든 부품이면 「규격」 칸(다시 고르기)을, 검사용 속성이 있으면 「속성」 칸(읽기 전용)을 보여준다.
 * 규격을 적용하면 정의가 새로 만들어지고(이름·치수·무게·색 포함) 왼쪽 위 꼭짓점은 그대로다.
 */
@Composable
private fun SpecSection(state: BenchState, p: Part, library: Library) {
    val template = p.spec.props[Props.TEMPLATE]?.let { id -> library.items.firstOrNull { it.id == id } }
    val param = template?.parametric
    if (template != null && param != null) {
        val current = ParamValues.fromProps(param.params, p.spec.props)
        var texts by remember(p.id, current) { mutableStateOf(current.raw) }
        val values = validValues(param.params, texts)
        HorizontalDivider()
        Text("규격 (${template.spec.name})", style = MaterialTheme.typography.labelMedium)
        ParamFields(param.params, texts) { texts = it }
        TextButton(
            enabled = values != null && values != current,
            onClick = { state.updatePart(p.id) { it.withSpec(template.instantiate(values!!)) } },
        ) { Text("규격 적용") }
    }
    val shown = p.spec.props.filterKeys { it != Props.TEMPLATE && !it.startsWith(Props.PARAM_PREFIX) }
    if (shown.isNotEmpty()) {
        Text("속성", style = MaterialTheme.typography.labelMedium)
        shown.toSortedMap().forEach { (k, v) ->
            val value = if (k == Props.MATERIAL) Materials.byId(v)?.label ?: v else v
            Text("${Props.label(k)}: $value", style = MaterialTheme.typography.bodySmall)
        }
    }
    if (template != null || shown.isNotEmpty()) HorizontalDivider()
}
