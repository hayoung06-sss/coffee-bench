package com.hayoung.coffeebench.render2d

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hayoung.coffeebench.core.Net
import com.hayoung.coffeebench.core.Severity

/**
 * 왼쪽 「검사」 탭. 오류·경고 목록(누르면 관련 부품·연결을 선택하고 작업대에서 강조)과 넷 목록(이름 바꾸기).
 * 검사는 배치가 바뀔 때마다 자동으로 다시 한다.
 */
@Composable
fun ChecksPanel(state: BenchState, modifier: Modifier = Modifier) {
    val a = state.analysis
    var renaming by remember { mutableStateOf<Net?>(null) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            if (a.issues.isEmpty()) "문제 없음" else "오류 ${a.errorCount} · 경고 ${a.warningCount}",
            style = MaterialTheme.typography.titleSmall,
        )
        if (state.focusedIssue != null) {
            TextButton(onClick = { state.focusedIssue = null }) { Text("모든 문제 표시", style = MaterialTheme.typography.labelSmall) }
        }
        a.issues.sortedBy { it.severity }.forEach { issue ->
            val focused = issue == state.focusedIssue
            Row(
                Modifier.fillMaxWidth()
                    .rowHighlight(focused)
                    .clickWithShift {
                        state.focusedIssue = issue
                        state.selectedConnection = issue.connections.singleOrNull()
                        state.selection = if (state.selectedConnection != null) emptySet() else issue.parts
                    }
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier.padding(top = 4.dp).size(10.dp)
                        .background(if (issue.severity == Severity.Error) OverlapRed else WarningOrange, CircleShape),
                )
                Column {
                    Text(issue.kind, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Text(issue.message, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        // 브레드보드 빈 칸처럼 부품 핀이 하나도 쓰지 않는 넷은 뺀다.
        val wired = state.layout.connections.flatMap { listOf(it.from, it.to) }.toSet()
        val nets = a.nets.filter { n ->
            val partPins = n.pins.count { state.layout.part(it.part)?.spec?.electrical?.acceptsInserts != true }
            partPins >= 2 || (partPins >= 1 && n.pins.any { it in wired })
        }
        Text("넷 ${nets.size}개", style = MaterialTheme.typography.titleSmall)
        Text("부품 핀이 이어진 넷만 보입니다. 핀에 마우스를 올리면 그 넷이 강조됩니다.", style = MaterialTheme.typography.labelSmall)
        nets.forEach { n ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(n.name + (n.volts?.let { " (${fmtV(it)})" } ?: ""), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text("핀 ${n.pins.size}개", style = MaterialTheme.typography.labelSmall)
                }
                TextButton(onClick = { renaming = n }) { Text("이름", style = MaterialTheme.typography.labelSmall) }
            }
        }
    }
    renaming?.let { n ->
        RenameDialog(n.name, onDismiss = { renaming = null }) { name ->
            state.edit(state.layout.renameNet(n.key, name))
            renaming = null
        }
    }
}

private fun fmtV(v: Double) = com.hayoung.coffeebench.core.fmtNumber(v) + "V"
