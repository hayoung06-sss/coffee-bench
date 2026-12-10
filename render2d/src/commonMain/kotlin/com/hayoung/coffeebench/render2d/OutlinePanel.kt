package com.hayoung.coffeebench.render2d

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hayoung.coffeebench.core.GroupId
import com.hayoung.coffeebench.core.Part
import com.hayoung.coffeebench.core.PartId
import com.hayoung.coffeebench.core.SetId

/** 목록 행 배경: 선택이면 강조색, 마우스를 올리면 옅은 회색, 손가락 모양 커서. */
@Composable
internal fun Modifier.rowHighlight(selected: Boolean): Modifier {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val color = when {
        selected -> MaterialTheme.colorScheme.secondaryContainer
        hovered -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
        else -> Color.Transparent
    }
    return this.hoverable(source).pointerHoverIcon(PointerIcon.Hand).background(color)
}

/** 클릭 시 Shift 여부를 함께 알려준다. */
internal fun Modifier.clickWithShift(onClick: (shift: Boolean) -> Unit) = pointerInput(onClick) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent()
            // 행 안의 버튼이 처리한 클릭은 무시한다.
            if (e.type == PointerEventType.Release && e.changes.none { it.isConsumed }) onClick(e.keyboardModifiers.isShiftPressed)
        }
    }
}

/**
 * 왼쪽 "배치 목록" 탭. 묶음 계층과 부품, 그 아래 세트 목록.
 * 행 클릭: 선택(묶음은 안의 부품 전체), Shift+클릭: 선택에 더하기/빼기. 「보임/숨김」: 화면 표시 전환.
 */
@Composable
fun OutlinePanel(state: BenchState, modifier: Modifier = Modifier) {
    var renaming by remember { mutableStateOf<Rename?>(null) }
    val layout = state.layout

    fun select(ids: Set<PartId>, shift: Boolean) {
        state.selection = if (!shift) ids
        else if (state.selection.containsAll(ids)) state.selection - ids
        else state.selection + ids
    }

    Column(modifier.verticalScroll(rememberScrollState()).padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("부품 ${layout.parts.size}개", style = MaterialTheme.typography.labelSmall)

        @Composable
        fun partRow(p: Part, depth: Int) {
            Row(
                Modifier.fillMaxWidth()
                    .rowHighlight(p.id in state.selection)
                    .clickWithShift { shift -> select(setOf(p.id), shift) }
                    .padding(start = (depth * 14).dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisibilityToggle(!p.hidden) { state.setHidden(setOf(p.id), !it) }
                Text(
                    p.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (layout.isVisible(p)) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                )
            }
        }

        @Composable
        fun groupRow(g: GroupId, depth: Int) {
            val group = layout.group(g) ?: return
            val members = layout.partsInGroup(g)
            val ids = members.map { it.id }.toSet()
            Row(
                Modifier.fillMaxWidth()
                    .rowHighlight(ids.isNotEmpty() && state.selection.containsAll(ids))
                    .clickWithShift { shift -> select(ids, shift) }
                    .padding(start = (depth * 14).dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisibilityToggle(members.any { !it.hidden }) { show -> state.setHidden(ids, !show) }
                Text("▣ ${group.name}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = { renaming = Rename.OfGroup(g, group.name) }) { Text("이름", style = MaterialTheme.typography.labelSmall) }
            }
            layout.groups.filter { it.parent == g }.forEach { groupRow(it.id, depth + 1) }
            layout.parts.filter { it.group == g }.forEach { partRow(it, depth + 1) }
        }

        layout.groups.filter { it.parent == null }.forEach { groupRow(it.id, 0) }
        layout.parts.filter { it.group == null }.forEach { partRow(it, 0) }

        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("세트", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TextButton(
                enabled = state.selection.isNotEmpty(),
                onClick = { state.addSetFromSelection("세트 ${layout.sets.size + 1}") },
            ) { Text("선택으로 새 세트", style = MaterialTheme.typography.labelSmall) }
        }
        if (layout.sets.isEmpty()) {
            Text("세트는 여러 부품에 붙이는 이름표입니다. 한 부품이 여러 세트에 속할 수 있습니다.", style = MaterialTheme.typography.labelSmall)
        }
        layout.sets.forEach { s ->
            val members = layout.partsInSet(s.id).map { it.id }.toSet()
            Row(
                Modifier.fillMaxWidth()
                    .rowHighlight(members.isNotEmpty() && state.selection.containsAll(members))
                    .clickWithShift { shift -> select(members, shift) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisibilityToggle(!s.hidden) { show -> state.edit(layout.updateSet(s.id) { it.copy(hidden = !show) }) }
                Text("${s.name} (${members.size})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.padding(start = 28.dp), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                SmallButton("+선택", state.selection.isNotEmpty()) { state.edit(layout.setMembership(state.selection, s.id, true)) }
                SmallButton("−선택", state.selection.isNotEmpty()) { state.edit(layout.setMembership(state.selection, s.id, false)) }
                SmallButton("이름", true) { renaming = Rename.OfSet(s.id, s.name) }
                SmallButton("삭제", true) { state.edit(layout.removeSet(s.id)) }
            }
        }
    }

    renaming?.let { r ->
        RenameDialog(r.current, onDismiss = { renaming = null }) { name ->
            when (r) {
                is Rename.OfGroup -> state.edit(state.layout.renameGroup(r.id, name))
                is Rename.OfSet -> state.edit(state.layout.updateSet(r.id) { it.copy(name = name) })
            }
            renaming = null
        }
    }
}

private sealed interface Rename {
    val current: String
    data class OfGroup(val id: GroupId, override val current: String) : Rename
    data class OfSet(val id: SetId, override val current: String) : Rename
}

@Composable
private fun SmallButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) { Text(text, style = MaterialTheme.typography.labelSmall) }
}

@Composable
private fun VisibilityToggle(visible: Boolean, onChange: (Boolean) -> Unit) {
    // 눈 아이콘: 보이면 강조색 눈, 숨겼으면 흐린 빗금 눈. 툴팁 대신 접근성 설명을 단다.
    IconButton(onClick = { onChange(!visible) }, modifier = Modifier.size(32.dp)) {
        Icon(
            if (visible) BenchIcons.Visible else BenchIcons.Hidden,
            contentDescription = if (visible) "보임 (눌러서 숨기기)" else "숨김 (눌러서 보이기)",
            tint = if (visible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(18.dp),
        )
    }
    Spacer(Modifier.width(2.dp))
}

@Composable
internal fun RenameDialog(current: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("이름 바꾸기") },
        text = { OutlinedTextField(text, { text = it }, singleLine = true) },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onConfirm(text.trim()) }) { Text("확인") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
