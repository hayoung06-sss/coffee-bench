package com.hayoung.coffeebench.render2d

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hayoung.coffeebench.core.Angle
import com.hayoung.coffeebench.core.Calibration
import com.hayoung.coffeebench.core.Length
import com.hayoung.coffeebench.core.Library
import com.hayoung.coffeebench.core.LibraryItem
import com.hayoung.coffeebench.core.ParamValues
import com.hayoung.coffeebench.core.PartSpec
import com.hayoung.coffeebench.core.Size3
import com.hayoung.coffeebench.core.Vec2
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * 데스크톱·모바일 공용 작업대 화면.
 *
 * @param state 배치와 화면 상태. 파일 열기·저장은 앱이 이 상태를 읽고 써서 처리한다.
 * @param library 기본 부품 + 개인 부품. 바뀌면 [onLibraryChange]로 알린다(앱이 개인 부품을 저장).
 * @param calibration 현재 화면의 보정값. null이면 아직 보정하지 않은 화면.
 * @param fallbackPxPerMm 보정 전에 쓸 추정값(운영체제가 알려준 DPI 기준).
 * @param displayName 보정값이 묶인 화면 이름(상태 표시줄에 표시).
 * @param notice 앱이 띄울 한 줄 알림(저장됨, 오류 등).
 * @param showUndoRedoButtons 도구 모음에 실행 취소·다시 실행 버튼을 둘지. 단축키가 없는 모바일에서만 켠다.
 */
@Composable
fun BenchScreen(
    state: BenchState,
    library: Library,
    onLibraryChange: (Library) -> Unit,
    calibration: Calibration?,
    fallbackPxPerMm: Double,
    displayName: String,
    onCalibrationChange: (Calibration) -> Unit,
    notice: String? = null,
    showUndoRedoButtons: Boolean = false,
) {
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
                Workbench(state, library, onLibraryChange, calibration, displayName, notice, showUndoRedoButtons, onCalibrate = { calibrating = true })
            }
        }
    }
}

/**
 * 작업대 화면의 최소 크기(dp). 이보다 좁으면 도구 모음이 잘린다(연결 버튼 추가 후 측정).
 * 데스크톱 창의 최소 크기로 쓴다.
 */
object BenchScreenSize {
    const val MIN_WIDTH_DP = 1300
    const val MIN_HEIGHT_DP = 760
}

/** 놓기를 기다리는 규격 부품. */
private data class PendingPlacement(val item: LibraryItem, val at: Vec2?)

@OptIn(ExperimentalTime::class)
private fun nowMs() = Clock.System.now().toEpochMilliseconds()

@Composable
private fun Workbench(
    state: BenchState,
    library: Library,
    onLibraryChange: (Library) -> Unit,
    calibration: Calibration?,
    displayName: String,
    notice: String?,
    showUndoRedoButtons: Boolean,
    onCalibrate: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    var addDialog by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<PendingPlacement?>(null) }
    var leftOpen by remember { mutableStateOf(true) }
    var rightOpen by remember { mutableStateOf(true) }
    var leftTab by remember { mutableIntStateOf(0) }
    var localNotice by remember { mutableStateOf<String?>(null) }
    // 라이브러리에서 끌고 있는 항목과 창 기준 위치.
    var dragItem by remember { mutableStateOf<LibraryItem?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }

    fun placeItem(item: LibraryItem, at: Vec2?) {
        if (item.parametric != null) {
            pending = PendingPlacement(item, at)
            return
        }
        state.place(item.spec, at)
        onLibraryChange(library.markUsed(item.id, nowMs()))
        focus.requestFocus()
    }

    fun dropAt(windowPos: Offset): Vec2? {
        val local = windowPos - state.canvasOrigin
        val inside = local.x in 0f..state.viewSize.width && local.y in 0f..state.viewSize.height
        return if (inside) state.toWorld(local) else null
    }

    val drag = LibraryDragCallbacks(
        onStart = { item, pos -> dragItem = item; dragPos = pos },
        onMove = { dragPos = it },
        onEnd = {
            val item = dragItem
            dragItem = null
            if (item != null) dropAt(dragPos)?.let { placeItem(item, it) }
        },
        onCancel = { dragItem = null },
    )

    fun saveToLibrary(spec: PartSpec) {
        onLibraryChange(library.upsert(LibraryItem("user:${nowMs()}", spec, builtIn = false, lastUsed = nowMs())))
        localNotice = "「${spec.name}」을(를) 내 라이브러리에 저장했습니다"
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned { rootOrigin = it.boundsInWindow().topLeft }) {
        Column(Modifier.fillMaxSize()) {
            Toolbar(
                state,
                onAddBox = { addDialog = true },
                showUndoRedo = showUndoRedoButtons,
                onCalibrate = onCalibrate,
                leftOpen = leftOpen, onToggleLeft = { leftOpen = !leftOpen },
                rightOpen = rightOpen, onToggleRight = { rightOpen = !rightOpen },
            )
            HorizontalDivider()
            Row(Modifier.weight(1f).fillMaxWidth()) {
                if (leftOpen) {
                    Column(Modifier.width(330.dp).fillMaxHeight()) {
                        SecondaryTabRow(selectedTabIndex = leftTab) {
                            Tab(leftTab == 0, { leftTab = 0 }, text = { Text("라이브러리") })
                            Tab(leftTab == 1, { leftTab = 1 }, text = { Text("배치 목록") })
                            Tab(leftTab == 2, { leftTab = 2 }, text = { CheckTabLabel(state) })
                        }
                        if (leftTab == 0) {
                            LibraryPanel(
                                library,
                                onAdd = { placeItem(it, null) },
                                onDelete = { onLibraryChange(library.remove(it.id)) },
                                drag = drag,
                                modifier = Modifier.weight(1f),
                            )
                        } else if (leftTab == 1) {
                            OutlinePanel(state, Modifier.weight(1f))
                        } else {
                            ChecksPanel(state, Modifier.weight(1f))
                        }
                    }
                    VerticalDivider()
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .focusRequester(focus)
                        .focusable()
                        .onKeyEvent { handleKey(state, it) },
                ) {
                    BenchCanvas(state, onFocusRequest = { focus.requestFocus() }, modifier = Modifier.fillMaxSize())
                    PartContextMenu(state, onSaveToLibrary = ::saveToLibrary)
                }
                if (rightOpen) {
                    VerticalDivider()
                    InspectorPanel(state, library, onSaveToLibrary = ::saveToLibrary, modifier = Modifier.width(290.dp))
                }
            }
            HorizontalDivider()
            StatusBar(state, calibration, displayName, localNotice ?: notice)
        }

        // 끌고 있는 부품을 실제 크기로 미리 보여준다.
        dragItem?.let { item ->
            Canvas(Modifier.fillMaxSize()) {
                // 규격 부품은 기본 규격으로 만든 크기를 보여준다.
                val s = item.parametric?.let { item.instantiate(ParamValues.defaults(it.params)).size } ?: item.spec.size
                val w = (s.w.mm * state.scale).toFloat()
                val h = (s.h.mm * state.scale).toFloat()
                val c = dragPos - rootOrigin
                val color = item.spec.color?.toColor() ?: androidx.compose.ui.graphics.Color.Gray
                drawRect(color.copy(alpha = 0.3f), c - Offset(w / 2, h / 2), Size(w, h))
                drawRect(color, c - Offset(w / 2, h / 2), Size(w, h), style = Stroke(1.5f))
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(localNotice) {
        if (localNotice != null) {
            kotlinx.coroutines.delay(4000)
            localNotice = null
        }
    }

    if (addDialog) {
        AddBoxDialog(
            onAdd = { spec, save ->
                state.place(spec)
                if (save) saveToLibrary(spec)
                addDialog = false
                focus.requestFocus()
            },
            onDismiss = {
                addDialog = false
                focus.requestFocus()
            },
        )
    }
    pending?.let { p ->
        val param = p.item.parametric!!
        ParamDialog(
            title = p.item.spec.name,
            defs = param.params,
            initial = ParamValues.defaults(param.params),
            confirmLabel = "놓기",
            onConfirm = { values ->
                state.place(p.item.instantiate(values), p.at)
                onLibraryChange(library.markUsed(p.item.id, nowMs()))
                pending = null
                focus.requestFocus()
            },
            onDismiss = { pending = null },
        )
    }
}

private fun handleKey(state: BenchState, e: KeyEvent): Boolean {
    if (e.type == KeyEventType.KeyDown && e.key == Key.Escape && state.tool == Tool.Connect) {
        // 그리던 선이 있으면 그것만 취소, 없으면 연결 도구를 끈다.
        if (state.draft != null) state.draft = null else state.switchTool(Tool.Select)
        return true
    }
    if (e.type == KeyEventType.KeyDown && !e.isCtrlPressed && e.key == Key.W) {
        state.switchTool(if (state.tool == Tool.Connect) Tool.Select else Tool.Connect)
        return true
    }
    if (e.key == Key.Spacebar) {
        state.spaceHeld = e.type == KeyEventType.KeyDown
        return true
    }
    if (e.type != KeyEventType.KeyDown) return false
    when {
        e.key == Key.Delete || e.key == Key.Backspace -> state.deleteSelected()
        e.isCtrlPressed && e.key == Key.Z && e.isShiftPressed -> state.redo()
        e.isCtrlPressed && e.key == Key.Z -> state.undo()
        e.isCtrlPressed && e.key == Key.Y -> state.redo()
        e.isCtrlPressed && e.key == Key.D -> state.duplicateSelected()
        e.isCtrlPressed && e.key == Key.A -> state.selectAll()
        e.isCtrlPressed && e.key == Key.G && e.isShiftPressed -> state.ungroupSelected()
        e.isCtrlPressed && e.key == Key.G -> state.groupSelected()
        !e.isCtrlPressed && e.key == Key.H -> state.setHidden(state.selection, true)
        !e.isCtrlPressed && e.key == Key.R -> state.rotateSelected(Angle.deg(if (e.isShiftPressed) -90 else 90))
        e.key == Key.Escape -> {
            state.selection = emptySet()
            state.selectedConnection = null
            state.focusedIssue = null
        }
        else -> return false
    }
    return true
}

@Composable
private fun Toolbar(
    state: BenchState,
    onAddBox: () -> Unit,
    showUndoRedo: Boolean,
    onCalibrate: () -> Unit,
    leftOpen: Boolean, onToggleLeft: () -> Unit,
    rightOpen: Boolean, onToggleRight: () -> Unit,
) {
    var snapOpen by remember { mutableStateOf(false) }
    val has = state.selection.isNotEmpty()

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        TextButton(onClick = onToggleLeft) { Text(if (leftOpen) "◧ 패널 닫기" else "◧ 패널") }
        TextButton(onClick = onAddBox) { Text("상자 추가") }
        val connecting = state.tool == Tool.Connect
        TextButton(
            onClick = { state.switchTool(if (connecting) Tool.Select else Tool.Connect) },
            colors = if (connecting) androidx.compose.material3.ButtonDefaults.textButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
            ) else androidx.compose.material3.ButtonDefaults.textButtonColors(),
        ) { Text(if (connecting) "연결 중 (Esc)" else "연결 (W)") }
        Spacer(Modifier.width(8.dp))
        if (showUndoRedo) {
            TextButton(onClick = state::undo, enabled = state.history.canUndo) { Text("실행 취소") }
            TextButton(onClick = state::redo, enabled = state.history.canRedo) { Text("다시 실행") }
        }
        TextButton(onClick = state::duplicateSelected, enabled = has) { Text("복제") }
        TextButton(onClick = { state.rotateSelected(Angle.deg(90)) }, enabled = has) { Text("90° 회전") }
        TextButton(onClick = { state.groupSelected() }, enabled = state.canGroup) { Text("묶기") }
        TextButton(onClick = state::ungroupSelected, enabled = state.selectedParts().any { it.group != null }) { Text("묶음 풀기") }
        TextButton(onClick = state::deleteSelected, enabled = has) { Text("삭제") }
        Spacer(Modifier.weight(1f))
        Box {
            TextButton(onClick = { snapOpen = true }) { Text("스냅 ${state.snapStep.mm}mm ▾") }
            DropdownMenu(expanded = snapOpen, onDismissRequest = { snapOpen = false }) {
                SnapSteps.forEach { step ->
                    DropdownMenuItem(text = { Text("${step.mm}mm") }, onClick = { state.snapStep = step; snapOpen = false })
                }
            }
        }
        TextButton(onClick = state::resetZoom) { Text("실제 크기") }
        TextButton(onClick = onCalibrate) { Text("화면 보정") }
        TextButton(onClick = onToggleRight) { Text(if (rightOpen) "패널 닫기 ◨" else "패널 ◨") }
    }
}

@Composable
private fun StatusBar(state: BenchState, calibration: Calibration?, displayName: String, notice: String?) {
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
        if (state.selection.isNotEmpty()) Text("선택 ${state.selection.size}", style = style)
        if (overlapCount > 0) {
            Text("겹침 $overlapCount", style = style, color = OverlapRed, fontWeight = FontWeight.Bold)
        }
        val a = state.analysis
        if (a.errorCount > 0) Text("오류 ${a.errorCount}", style = style, color = OverlapRed, fontWeight = FontWeight.Bold)
        if (a.warningCount > 0) Text("경고 ${a.warningCount}", style = style, color = WarningOrange, fontWeight = FontWeight.Bold)
        if (state.tool == Tool.Connect) {
            Text(
                if (state.draft == null) "연결: 시작 핀을 클릭하세요" else "연결: 끝 핀을 클릭(빈 곳 클릭은 꺾임점, 우클릭·Esc는 취소)",
                style = style, color = MaterialTheme.colorScheme.primary,
            )
        }
        notice?.let { Text(it, style = style, color = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.weight(1f))
        if (calibration != null) {
            Text("보정 ${fmt3(calibration.pxPerMm)} px/mm · $displayName", style = style)
        } else {
            Text("보정 안 됨 ($displayName) — 실제 크기가 맞지 않을 수 있습니다", style = style, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun AddBoxDialog(onAdd: (PartSpec, Boolean) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("상자") }
    var w by remember { mutableStateOf("20") }
    var h by remember { mutableStateOf("10") }
    var d by remember { mutableStateOf("5") }
    var save by remember { mutableStateOf(false) }
    val sizes = listOf(w, h, d).map(::parseMm)
    val valid = name.isNotBlank() && sizes.all { it != null && it >= 0.01 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("상자 추가") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("이름") }, singleLine = true)
                OutlinedTextField(w, { w = it }, label = { Text("가로 (mm)") }, singleLine = true, isError = sizes[0] == null)
                OutlinedTextField(h, { h = it }, label = { Text("세로 (mm)") }, singleLine = true, isError = sizes[1] == null)
                OutlinedTextField(d, { d = it }, label = { Text("높이 (mm)") }, singleLine = true, isError = sizes[2] == null)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(save, { save = it })
                    Text("내 라이브러리에도 저장")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { onAdd(PartSpec(name.trim(), Size3.mm(sizes[0]!!, sizes[1]!!, sizes[2]!!)), save) },
            ) { Text("추가") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/** "12,5"처럼 쉼표 소수점도 받는다. */
internal fun parseMm(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

/** mm 값을 소수 둘째 자리까지 표시한다. */
internal fun fmt(mm: Double): String = Length.mm(mm).toString().removeSuffix("mm")

/** 양수 값을 소수 셋째 자리까지 표시한다. */
internal fun fmt3(v: Double): String {
    val r = (v * 1000).roundToInt()
    return "${r / 1000}.${(r % 1000).toString().padStart(3, '0')}"
}

@Composable
private fun CheckTabLabel(state: BenchState) {
    val a = state.analysis
    val color = when {
        a.errorCount > 0 -> OverlapRed
        a.warningCount > 0 -> WarningOrange
        else -> androidx.compose.ui.graphics.Color.Unspecified
    }
    Text(if (a.issues.isEmpty()) "검사" else "검사 ${a.issues.size}", color = color)
}
