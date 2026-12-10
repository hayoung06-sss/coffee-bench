package com.hayoung.coffeebench.render2d

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.hayoung.coffeebench.core.ParamDef
import com.hayoung.coffeebench.core.ParamValues

/**
 * 규격 입력칸 묶음. [texts]는 입력 중인 원문(키 → 문자열)이고, 바뀔 때마다 [onChange]로 알린다.
 * 모두 올바르면 [validValues]가 정규화된 값을 준다.
 */
@Composable
fun ParamFields(defs: List<ParamDef>, texts: Map<String, String>, onChange: (Map<String, String>) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        defs.forEach { d ->
            val text = texts[d.key] ?: d.default
            when (d) {
                is ParamDef.ChoiceParam -> ChoiceField(d, text) { onChange(texts + (d.key to it)) }
                is ParamDef.IntParam -> OutlinedTextField(
                    text, { onChange(texts + (d.key to it)) },
                    label = { Text("${d.label} (${d.range.first}~${d.range.last})", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true, isError = d.normalize(text) == null,
                    textStyle = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth(),
                )
                is ParamDef.NumberParam -> NumberField(d, text) { onChange(texts + (d.key to it)) }
            }
        }
    }
}

fun validValues(defs: List<ParamDef>, texts: Map<String, String>): ParamValues? {
    val out = defs.associate { d -> d.key to (d.normalize(texts[d.key] ?: d.default) ?: return null) }
    return ParamValues(out)
}

@Composable
private fun ChoiceField(d: ParamDef.ChoiceParam, value: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = d.options.firstOrNull { it.id == value }?.label ?: value
    Column {
        Text(d.label, style = MaterialTheme.typography.labelSmall)
        Box {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                Text("$current ▾", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            DropdownMenu(open, { open = false }, modifier = Modifier.heightIn(max = 360.dp)) {
                d.options.forEach { o ->
                    DropdownMenuItem(text = { Text(o.label) }, onClick = { onPick(o.id); open = false })
                }
            }
        }
    }
}

@Composable
private fun NumberField(d: ParamDef.NumberParam, text: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            text, onChange,
            label = { Text(d.label, style = MaterialTheme.typography.labelSmall) },
            singleLine = true, isError = d.normalize(text) == null,
            textStyle = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f),
        )
        if (d.suggestions.isNotEmpty()) {
            Box {
                TextButton(onClick = { open = true }) { Text("표준값 ▾", style = MaterialTheme.typography.labelSmall) }
                DropdownMenu(open, { open = false }, modifier = Modifier.heightIn(max = 360.dp)) {
                    d.suggestions.forEach { s ->
                        DropdownMenuItem(text = { Text(s) }, onClick = { onChange(s); open = false })
                    }
                }
            }
        }
    }
}

/** 놓기 전에 규격을 묻는 대화상자. */
@Composable
fun ParamDialog(
    title: String,
    defs: List<ParamDef>,
    initial: ParamValues,
    confirmLabel: String,
    onConfirm: (ParamValues) -> Unit,
    onDismiss: () -> Unit,
) {
    var texts by remember { mutableStateOf(initial.raw) }
    val values = validValues(defs, texts)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { ParamFields(defs, texts) { texts = it } },
        confirmButton = { TextButton(enabled = values != null, onClick = { onConfirm(values!!) }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
