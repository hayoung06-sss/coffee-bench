package com.hayoung.coffeebench.render2d

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hayoung.coffeebench.core.Library
import com.hayoung.coffeebench.core.LibraryItem
import com.hayoung.coffeebench.core.LibrarySort

/** 라이브러리 → 작업대 드래그 콜백. 위치는 창 기준 px. */
class LibraryDragCallbacks(
    val onStart: (LibraryItem, Offset) -> Unit,
    val onMove: (Offset) -> Unit,
    val onEnd: () -> Unit,
    val onCancel: () -> Unit,
)

@Composable
fun LibraryPanel(
    library: Library,
    onAdd: (LibraryItem) -> Unit,
    onDelete: (LibraryItem) -> Unit,
    drag: LibraryDragCallbacks,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf(emptySet<String>()) }
    var sort by remember { mutableStateOf(LibrarySort.Name) }
    var sortOpen by remember { mutableStateOf(false) }
    var tagsExpanded by remember { mutableStateOf(false) }
    val results = library.search(query, tags, sort)

    Column(modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            query, { query = it },
            placeholder = { Text("검색 (이름·태그·메모)", style = MaterialTheme.typography.bodySmall) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${results.size}개", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
            Box {
                TextButton(onClick = { sortOpen = true }) { Text("정렬: ${sort.label} ▾", style = MaterialTheme.typography.labelSmall) }
                DropdownMenu(sortOpen, { sortOpen = false }) {
                    LibrarySort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { sort = s; sortOpen = false })
                    }
                }
            }
        }
        // 태그가 많으면 접어 둔다.
        val allTags = library.allTags
        // 접었을 때는 태그 한 줄만 보인다.
        Box(Modifier.fillMaxWidth().heightIn(max = if (tagsExpanded) 400.dp else TagChipHeight).verticalScroll(rememberScrollState())) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                allTags.forEach { t ->
                    TagChip(t, selected = t in tags, onClick = { tags = if (t in tags) tags - t else tags + t })
                }
            }
        }
        if (allTags.size > 8) {
            TextButton(onClick = { tagsExpanded = !tagsExpanded }) {
                Text(if (tagsExpanded) "태그 접기" else "태그 모두 보기", style = MaterialTheme.typography.labelSmall)
            }
        }
        HorizontalDivider()
        LazyColumn(Modifier.weight(1f)) {
            items(results, key = { it.id }) { item -> LibraryRow(item, onAdd, onDelete, drag) }
        }
        Text("항목을 작업대로 끌어다 놓거나 「추가」를 누르세요.", style = MaterialTheme.typography.labelSmall)
    }
}

private val TagChipHeight = 26.dp
private val TagChipShape = RoundedCornerShape(8.dp)

/** 태그 켜기/끄기 칩. 배경·테두리·호버 표시를 칩 전체에 한 번만 그린다. */
@Composable
private fun TagChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .height(TagChipHeight)
            .clip(TagChipShape)
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .border(1.dp, if (selected) colors.secondary else colors.outlineVariant, TagChipShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun LibraryRow(item: LibraryItem, onAdd: (LibraryItem) -> Unit, onDelete: (LibraryItem) -> Unit, drag: LibraryDragCallbacks) {
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val s = item.spec
    Row(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords = it }
            .pointerInput(item.id) {
                detectDragGestures(
                    onDragStart = { local -> coords?.let { drag.onStart(item, it.localToWindow(local)) } },
                    onDrag = { change, _ -> coords?.let { drag.onMove(it.localToWindow(change.position)) } },
                    onDragEnd = drag.onEnd,
                    onDragCancel = drag.onCancel,
                )
            }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(12.dp).background(
                s.color?.toColor() ?: MaterialTheme.colorScheme.primaryContainer,
                RoundedCornerShape(2.dp),
            ),
        )
        Column(Modifier.weight(1f)) {
            Text(s.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val dims = if (item.parametric != null) {
                "길이 가변 × ${fmt(s.size.h.mm)} × ${fmt(s.size.d.mm)}"
            } else {
                "${fmt(s.size.w.mm)} × ${fmt(s.size.h.mm)} × ${fmt(s.size.d.mm)}"
            }
            Text(
                dims + (s.weight?.let { " · $it" } ?: "") + if (!item.builtIn) " · 내 부품" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!item.builtIn) {
            TextButton(onClick = { onDelete(item) }) { Text("삭제", style = MaterialTheme.typography.labelSmall) }
        }
        TextButton(onClick = { onAdd(item) }) { Text("추가", style = MaterialTheme.typography.labelSmall) }
    }
}
