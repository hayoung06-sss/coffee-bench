package com.hayoung.coffeebench.render2d

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hayoung.coffeebench.core.Connection
import com.hayoung.coffeebench.core.Joint
import com.hayoung.coffeebench.core.Length
import com.hayoung.coffeebench.core.Medium
import com.hayoung.coffeebench.core.Part
import com.hayoung.coffeebench.core.PinDef
import com.hayoung.coffeebench.core.PinRef
import com.hayoung.coffeebench.core.PinRole
import com.hayoung.coffeebench.core.Rgb
import com.hayoung.coffeebench.core.fmtNumber
import com.hayoung.coffeebench.core.pathLength
import com.hayoung.coffeebench.core.pathOf
import com.hayoung.coffeebench.core.state

/** 전선 색 선택지. */
internal val WireColors: List<Rgb> = listOf(
    Rgb(0xD32F2F), Rgb(0x212121), Rgb(0xFBC02D), Rgb(0x388E3C), Rgb(0x1976D2),
    Rgb(0xF5F5F5), Rgb(0xF57C00), Rgb(0x6D4C41), Rgb(0x7B1FA2), Rgb(0x9E9E9E),
)

/** 목록에서 하나 고르는 단추. */
@Composable
internal fun <T> Picker(label: String, current: T, options: List<T>, show: (T) -> String, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall)
        Box {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                Text("${show(current)} ▾", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            DropdownMenu(open, { open = false }, modifier = Modifier.heightIn(max = 360.dp)) {
                options.forEach { o -> DropdownMenuItem(text = { Text(show(o)) }, onClick = { onPick(o); open = false }) }
            }
        }
    }
}

/** 선택한 연결의 인스펙터. 바꾼 종류·색은 다음 연결에도 쓴다. */
@Composable
fun ConnectionInspector(state: BenchState, c: Connection) {
    val a = state.analysis
    fun update(t: (Connection) -> Connection) = state.updateConnection(c.id) { old -> t(old).also { state.lastMedium = it.medium; state.lastJoint = it.joint; state.lastColor = it.color } }

    Text("연결", style = MaterialTheme.typography.titleSmall)
    Text("${a.pinLabel(c.from)} → ${a.pinLabel(c.to)}", style = MaterialTheme.typography.bodySmall)
    a.netOf(c.from)?.let { n -> Text("넷: ${n.name}", style = MaterialTheme.typography.bodySmall) }
    state.layout.pathOf(c)?.let { Text("경로 길이 약 ${fmtNumber(pathLength(it))}mm · 꺾임점 ${c.waypoints.size}개", style = MaterialTheme.typography.bodySmall) }

    val kinds = listOf("듀폰 점퍼", "단선 점퍼", "전선", "직접 연결")
    val kind = when (c.medium) { is Medium.Dupont -> 0; Medium.SolidJumper -> 1; is Medium.Wire -> 2; Medium.Direct -> 3 }
    Picker("종류", kind, kinds.indices.toList(), { kinds[it] }) { k ->
        val m = when (k) { 0 -> Medium.Dupont(200, "mm"); 1 -> Medium.SolidJumper; 2 -> Medium.Wire(24); else -> Medium.Direct }
        update { it.copy(medium = m, joint = Connection.defaultJoint(m)) }
    }
    when (val m = c.medium) {
        is Medium.Dupont -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f)) { Picker("길이", m.lengthMm, listOf(100, 200, 300), { "${it / 10}cm" }) { l -> update { it.copy(medium = m.copy(lengthMm = l)) } } }
            Box(Modifier.weight(1f)) { Picker("양 끝", m.ends, listOf("mm", "mf", "ff"), Medium::endsLabel) { e -> update { it.copy(medium = m.copy(ends = e)) } } }
        }
        is Medium.Wire -> Picker("굵기", m.awg, Medium.AWGS, { "$it AWG (지름 약 ${fmtNumber(Medium.awgOuterDiameter(it))}mm)" }) { g -> update { it.copy(medium = Medium.Wire(g)) } }
        else -> Unit
    }

    val joints = listOf("끼우기", "납땜", "납땜+열수축")
    val jointIdx = when (c.joint) { Joint.Plug -> 0; Joint.Solder -> 1; is Joint.SolderHeatShrink -> 2 }
    Picker("붙이는 방법", jointIdx, joints.indices.toList(), { joints[it] }) { j ->
        update { it.copy(joint = when (j) { 0 -> Joint.Plug; 1 -> Joint.Solder; else -> Joint.SolderHeatShrink(2.0, 10.0) }) }
    }
    (c.joint as? Joint.SolderHeatShrink)?.let { j ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f)) {
                Picker("튜브 지름", j.tubeDiaMm, Joint.TUBE_DIAMETERS, { "Ø${fmtNumber(it)}mm" }) { d -> update { it.copy(joint = j.copy(tubeDiaMm = d)) } }
            }
            Box(Modifier.weight(1f)) {
                LengthField("튜브 길이 (mm)", Length.mm(j.tubeLenMm), { l -> update { it.copy(joint = j.copy(tubeLenMm = l.mm)) } }, min = 1.0)
            }
        }
    }
    if (c.joint == Joint.Solder) Text("납땜 끝의 금속이 드러나 있습니다(다른 넷에 닿으면 오류).", style = MaterialTheme.typography.labelSmall)

    Text("색", style = MaterialTheme.typography.labelSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        WireColors.forEach { col ->
            val sel = c.color == col
            Box(
                Modifier.size(20.dp).background(col.toColor(), CircleShape)
                    .border(if (sel) 2.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                    .clickable { update { it.copy(color = col) } },
            )
        }
    }
    Row {
        TextButton(enabled = c.waypoints.isNotEmpty(), onClick = { update { it.copy(waypoints = emptyList()) } }) { Text("꺾임점 모두 지우기") }
        TextButton(onClick = state::deleteSelectedConnection) { Text("연결 삭제") }
    }
    Text("선을 끌면 꺾임점이 생기고, 꺾임점 손잡이를 끌어 옮깁니다(격자 스냅, Alt로 끄기).", style = MaterialTheme.typography.labelSmall)
}

/** 부품의 전기 칸: 상태(스위치), 핀 목록과 각 핀의 넷, 핀 추가·삭제. */
@Composable
fun PartElectricalSection(state: BenchState, p: Part) {
    val el = p.spec.electrical
    val a = state.analysis
    HorizontalDivider()
    Text("전기", style = MaterialTheme.typography.labelMedium)
    el.states?.let { st ->
        Picker(st.label, p.state ?: st.options.first().id, st.options.map { it.id }, { id -> st.options.first { it.id == id }.label }) {
            state.setPartState(p.id, it)
        }
    }
    if (el.acceptsInserts) {
        Text("구멍 ${el.pins.size}개 · 핀을 구멍 위에 놓으면 자동으로 이어집니다.", style = MaterialTheme.typography.bodySmall)
    } else {
        if (el.pins.isEmpty()) Text("핀이 없습니다. 아래에서 추가하세요.", style = MaterialTheme.typography.bodySmall)
        el.pins.forEach { pin ->
            val ref = PinRef(p.id, pin.id)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${pin.name}  ${roleLabel(pin.role)}", style = MaterialTheme.typography.bodySmall)
                    val net = a.netOf(ref)?.takeIf { it.pins.size > 1 }
                    val inserted = a.inserts[ref]?.let { "꽂힘: ${a.pinLabel(it)}" }
                    Text(listOfNotNull(net?.let { "넷 ${it.name}" }, inserted).joinToString(" · ").ifEmpty { "연결 없음" }, style = MaterialTheme.typography.labelSmall)
                }
                TextButton(onClick = {
                    state.edit(
                        state.layout.update(p.id) { it.copy(spec = it.spec.copy(electrical = el.copy(pins = el.pins - pin))) }
                            .removeConnections(state.layout.connections.filter { it.from == ref || it.to == ref }.map { it.id }.toSet()),
                    )
                }) { Text("삭제", style = MaterialTheme.typography.labelSmall) }
            }
        }
        AddPinForm(p) { pin -> state.updatePart(p.id) { it.copy(spec = it.spec.copy(electrical = el.copy(pins = el.pins + pin))) } }
    }
}

private val RoleKinds = listOf("수동", "전원 출력", "전원 입력", "GND", "GPIO", "신호 입력", "LED +", "LED −")

internal fun roleLabel(r: PinRole): String = when (r) {
    is PinRole.PowerOut -> "전원 출력 ${fmtNumber(r.volts)}V"
    is PinRole.PowerIn -> "전원 입력 ${fmtNumber(r.minV)}~${fmtNumber(r.maxV)}V"
    PinRole.Ground -> "GND"
    is PinRole.Gpio -> "GPIO (최대 ${fmtNumber(r.maxV)}V)"
    is PinRole.SignalIn -> "신호 입력 (최대 ${fmtNumber(r.maxV)}V)"
    PinRole.Passive -> "수동"
    PinRole.LedAnode -> "LED +"
    PinRole.LedCathode -> "LED −"
}

/** 핀 추가: 이름, 위치(부품 왼쪽 위 기준 mm), 역할, 역할에 필요한 전압. */
@Composable
private fun AddPinForm(p: Part, onAdd: (PinDef) -> Unit) {
    var open by remember { mutableStateOf(false) }
    if (!open) {
        TextButton(onClick = { open = true }) { Text("핀 추가") }
        return
    }
    var name by remember { mutableStateOf("") }
    var x by remember { mutableStateOf("0") }
    var y by remember { mutableStateOf("0") }
    var kind by remember { mutableStateOf(0) }
    var v1 by remember { mutableStateOf("3.3") }
    var v2 by remember { mutableStateOf("5") }
    val xv = parseMm(x)
    val yv = parseMm(y)
    val n1 = parseMm(v1)
    val n2 = parseMm(v2)
    val role: PinRole? = when (kind) {
        0 -> PinRole.Passive
        1 -> n1?.let { PinRole.PowerOut(it) }
        2 -> if (n1 != null && n2 != null && n1 <= n2) PinRole.PowerIn(n1, n2) else null
        3 -> PinRole.Ground
        4 -> if (n1 != null && n2 != null) PinRole.Gpio(n2, n1) else null
        5 -> n2?.let { PinRole.SignalIn(it) }
        6 -> PinRole.LedAnode
        else -> PinRole.LedCathode
    }
    val id = name.trim()
    val valid = id.isNotEmpty() && p.spec.electrical.pin(id) == null && xv != null && yv != null && role != null &&
        xv in 0.0..p.size.w.mm && yv in 0.0..p.size.h.mm
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("핀 추가 (위치는 부품 왼쪽 위 기준, 회전 전)", style = MaterialTheme.typography.labelSmall)
        OutlinedTextField(name, { name = it }, label = { Text("이름") }, singleLine = true, textStyle = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(x, { x = it }, label = { Text("x (mm)") }, singleLine = true, isError = xv == null, modifier = Modifier.weight(1f), textStyle = MaterialTheme.typography.bodySmall)
            OutlinedTextField(y, { y = it }, label = { Text("y (mm)") }, singleLine = true, isError = yv == null, modifier = Modifier.weight(1f), textStyle = MaterialTheme.typography.bodySmall)
        }
        Picker("역할", kind, RoleKinds.indices.toList(), { RoleKinds[it] }) { kind = it }
        val labels = when (kind) {
            1 -> "전압 (V)" to null
            2 -> "최소 (V)" to "최대 (V)"
            4 -> "출력 High (V)" to "최대 (V)"
            5 -> null to "최대 (V)"
            else -> null to null
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            labels.first?.let { OutlinedTextField(v1, { v1 = it }, label = { Text(it) }, singleLine = true, modifier = Modifier.weight(1f), textStyle = MaterialTheme.typography.bodySmall) }
            labels.second?.let { OutlinedTextField(v2, { v2 = it }, label = { Text(it) }, singleLine = true, modifier = Modifier.weight(1f), textStyle = MaterialTheme.typography.bodySmall) }
        }
        Row {
            TextButton(enabled = valid, onClick = {
                onAdd(PinDef(id, id, Length.mm(xv!!), Length.mm(yv!!), role!!))
                name = ""
                open = false
            }) { Text("추가") }
            TextButton(onClick = { open = false }) { Text("취소") }
        }
    }
}
