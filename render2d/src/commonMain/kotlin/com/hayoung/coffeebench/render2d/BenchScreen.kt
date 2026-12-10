package com.hayoung.coffeebench.render2d

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hayoung.coffeebench.core.Angle
import com.hayoung.coffeebench.core.Calibration
import com.hayoung.coffeebench.core.ExampleParts
import com.hayoung.coffeebench.core.Length
import com.hayoung.coffeebench.core.PartTemplate
import com.hayoung.coffeebench.core.Size3
import kotlin.math.roundToInt

/**
 * 데스크톱·모바일 공용 작업대 화면.
 *
 * @param calibration 현재 화면의 보정값. null이면 아직 보정하지 않은 화면.
 * @param fallbackPxPerMm 보정 전에 쓸 추정값(운영체제가 알려준 DPI 기준).
 * @param displayName 보정값이 묶인 화면 이름(상태 표시줄에 표시).
 */
@Composable
fun BenchScreen(
    calibration: Calibration?,
    fallbackPxPerMm: Double,
    displayName: String,
    onCalibrationChange: (Calibration) -> Unit,
) {
    val state = remember { BenchState() }
    state.pxPerMm = calibration?.pxPerMm ?: fallbackPxPerMm
    var calibrating by remember { mutableStateOf(false) }

    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            if (calibrating) {
                CalibrationScreen(
                    currentPxPerMm = state.pxPerMm,
                    onApply = {
                        onCalibrationChange(it)
                        calibrating = false
                    },
                    onCancel = { calibrating = false },
                )
            } else {
                Workbench(state, calibration, displayName, onCalibrate = { calibrating = true })
            }
        }
    }
}

@Composable
private fun Workbench(state: BenchState, calibration: Calibration?, displayName: String, onCalibrate: () -> Unit) {
    val focus = remember { FocusRequester() }
    var addDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Toolbar(state, onAddBox = { addDialog = true }, onCalibrate = onCalibrate)
        HorizontalDivider()
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .focusRequester(focus)
                .focusable()
                .onKeyEvent { handleKey(state, it) },
        ) {
            BenchCanvas(state, onFocusRequest = { focus.requestFocus() }, modifier = Modifier.fillMaxSize())
        }
        HorizontalDivider()
        StatusBar(state, calibration, displayName)
    }
    LaunchedEffect(Unit) { focus.requestFocus() }

    if (addDialog) {
        AddBoxDialog(
            onAdd = {
                state.addPart(it)
                addDialog = false
                focus.requestFocus()
            },
            onDismiss = {
                addDialog = false
                focus.requestFocus()
            },
        )
    }
}

private fun handleKey(state: BenchState, e: KeyEvent): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    when {
        e.key == Key.Delete || e.key == Key.Backspace -> state.deleteSelected()
        e.isCtrlPressed && e.key == Key.Z && e.isShiftPressed -> state.redo()
        e.isCtrlPressed && e.key == Key.Z -> state.undo()
        e.isCtrlPressed && e.key == Key.Y -> state.redo()
        e.isCtrlPressed && e.key == Key.D -> state.duplicateSelected()
        !e.isCtrlPressed && e.key == Key.R -> state.rotateSelected(Angle.deg(if (e.isShiftPressed) -90 else 90))
        e.key == Key.Escape -> state.selected = null
        else -> return false
    }
    return true
}

@Composable
private fun Toolbar(state: BenchState, onAddBox: () -> Unit, onCalibrate: () -> Unit) {
    var examplesOpen by remember { mutableStateOf(false) }
    var snapOpen by remember { mutableStateOf(false) }
    val hasSelection = state.selected != null

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        TextButton(onClick = onAddBox) { Text("상자 추가") }
        Box {
            TextButton(onClick = { examplesOpen = true }) { Text("예시 부품 ▾") }
            DropdownMenu(expanded = examplesOpen, onDismissRequest = { examplesOpen = false }) {
                ExampleParts.all.forEach { t ->
                    DropdownMenuItem(
                        text = { Text("${t.name}  (${t.size.w.mm}×${t.size.h.mm}×${t.size.d.mm})") },
                        onClick = {
                            state.addPart(t)
                            examplesOpen = false
                        },
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        TextButton(onClick = state::undo, enabled = state.history.canUndo) { Text("실행 취소") }
        TextButton(onClick = state::redo, enabled = state.history.canRedo) { Text("다시 실행") }
        TextButton(onClick = state::duplicateSelected, enabled = hasSelection) { Text("복제") }
        TextButton(onClick = { state.rotateSelected(Angle.deg(90)) }, enabled = hasSelection) { Text("90° 회전") }
        TextButton(onClick = state::deleteSelected, enabled = hasSelection) { Text("삭제") }
        Spacer(Modifier.weight(1f))
        Box {
            TextButton(onClick = { snapOpen = true }) { Text("스냅 ${state.snapStep.mm}mm ▾") }
            DropdownMenu(expanded = snapOpen, onDismissRequest = { snapOpen = false }) {
                SnapSteps.forEach { step ->
                    DropdownMenuItem(
                        text = { Text("${step.mm}mm") },
                        onClick = {
                            state.snapStep = step
                            snapOpen = false
                        },
                    )
                }
            }
        }
        TextButton(onClick = state::resetZoom) { Text("실제 크기 (100%)") }
        TextButton(onClick = onCalibrate) { Text("화면 보정") }
    }
}

@Composable
private fun StatusBar(state: BenchState, calibration: Calibration?, displayName: String) {
    val overlapCount = state.layout.overlappingIds().size
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val style = MaterialTheme.typography.bodySmall
        val c = state.cursor
        Text(if (c != null) "x ${fmt(c.x)}  y ${fmt(c.y)} mm" else "x –  y –", style = style)
        Text("배율 ${(state.zoom * 100).roundToInt()}%", style = style)
        state.selectedPart()?.let { p ->
            Text(
                "${p.name}  ${p.size.w.mm}×${p.size.h.mm}×${p.size.d.mm}mm  중심 (${fmt(p.center.x.mm)}, ${fmt(p.center.y.mm)})  ${p.rotation}",
                style = style,
            )
        }
        if (overlapCount > 0) {
            Text("겹침 $overlapCount", style = style, color = Color(0xFFD32F2F), fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.weight(1f))
        if (calibration != null) {
            Text("보정 ${fmt3(calibration.pxPerMm)} px/mm · $displayName", style = style)
        } else {
            Text(
                "보정 안 됨 ($displayName) — 실제 크기가 맞지 않을 수 있습니다",
                style = style,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun AddBoxDialog(onAdd: (PartTemplate) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("상자") }
    var w by remember { mutableStateOf("20") }
    var h by remember { mutableStateOf("10") }
    var d by remember { mutableStateOf("5") }
    val sizes = listOf(w, h, d).map(::parseMm)
    val valid = name.isNotBlank() && sizes.all { it != null && it > 0.0 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("상자 추가") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("이름") }, singleLine = true)
                OutlinedTextField(w, { w = it }, label = { Text("가로 (mm)") }, singleLine = true, isError = sizes[0] == null)
                OutlinedTextField(h, { h = it }, label = { Text("세로 (mm)") }, singleLine = true, isError = sizes[1] == null)
                OutlinedTextField(d, { d = it }, label = { Text("높이 (mm)") }, singleLine = true, isError = sizes[2] == null)
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { onAdd(PartTemplate(name.trim(), Size3.mm(sizes[0]!!, sizes[1]!!, sizes[2]!!))) },
            ) { Text("추가") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/** "12,5"처럼 쉼표 소수점도 받는다. 0.01mm 아래는 반올림된다. */
internal fun parseMm(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

/** mm 값을 소수 둘째 자리까지 표시한다. */
internal fun fmt(mm: Double): String = Length.mm(mm).toString().removeSuffix("mm")

/** 양수 값을 소수 셋째 자리까지 표시한다. */
internal fun fmt3(v: Double): String {
    val r = (v * 1000).roundToInt()
    return "${r / 1000}.${(r % 1000).toString().padStart(3, '0')}"
}
