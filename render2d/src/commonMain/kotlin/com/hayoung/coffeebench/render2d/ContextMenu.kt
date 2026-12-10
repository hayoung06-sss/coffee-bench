package com.hayoung.coffeebench.render2d

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import com.hayoung.coffeebench.core.Angle
import com.hayoung.coffeebench.core.PartSpec

/**
 * 부품 우클릭 메뉴. [BenchState.contextMenuAt] 위치(캔버스 기준 px)에 연다.
 * 「접착 지정」·「붙은 부품 보기」는 4단계 기능의 자리로, 아직 비활성이다.
 */
@Composable
fun PartContextMenu(state: BenchState, onSaveToLibrary: (PartSpec) -> Unit) {
    val at = state.contextMenuAt ?: return
    val close = { state.contextMenuAt = null }
    val single = state.singleSelected()
    // 크기 0인 기준점을 클릭 위치에 두고, 그 아래로 메뉴를 펼친다.
    Box(Modifier.offset { IntOffset(at.x.toInt(), at.y.toInt()) }) {
        DropdownMenu(expanded = true, onDismissRequest = close) {
            MenuItem("삭제", "Delete") { state.deleteSelected(); close() }
            MenuItem("복제", "Ctrl+D") { state.duplicateSelected(); close() }
            MenuItem("90° 회전", "R") { state.rotateSelected(Angle.deg(90)); close() }
            MenuItem("묶기", "Ctrl+G", enabled = state.canGroup) { state.groupSelected(); close() }
            MenuItem("묶음 풀기", "Ctrl+Shift+G", enabled = state.selectedParts().any { it.group != null }) { state.ungroupSelected(); close() }
            MenuItem("숨기기", "H") { state.setHidden(state.selection, true); close() }
            MenuItem("맨 앞으로", null) { state.bringSelectionToFront(); close() }
            MenuItem("라이브러리에 저장", null, enabled = single != null) { single?.let { onSaveToLibrary(it.spec) }; close() }
            HorizontalDivider()
            MenuItem("연결 시작", "W") { state.switchTool(Tool.Connect); close() }
            MenuItem("접착 지정 (4단계)", null, enabled = false) {}
            MenuItem("붙은 부품 보기 (4단계)", null, enabled = false) {}
        }
    }
}

@Composable
private fun MenuItem(label: String, shortcut: String?, enabled: Boolean = true, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        trailingIcon = shortcut?.let { { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
        enabled = enabled,
        onClick = onClick,
    )
}
