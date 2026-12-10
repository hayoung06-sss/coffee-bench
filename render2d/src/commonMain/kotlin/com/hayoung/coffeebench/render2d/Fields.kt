package com.hayoung.coffeebench.render2d

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import com.hayoung.coffeebench.core.Length

/**
 * 편집 중에는 기록을 남기지 않고, Enter를 누르거나 포커스를 잃을 때 한 번만 반영하는 입력칸.
 * 값이 밖에서 바뀌면(드래그, 실행 취소) 입력 중이 아닐 때 표시를 따라간다. Esc는 입력을 되돌린다.
 *
 * @param parse 올바르지 않으면 null. 그때는 반영하지 않고 오류로 표시한다.
 */
@Composable
fun <T> CommitField(
    label: String,
    value: T,
    format: (T) -> String,
    parse: (String) -> T?,
    onCommit: (T) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    enabled: Boolean = true,
) {
    val shown = format(value)
    var text by remember { mutableStateOf(shown) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(shown) { if (!focused) text = shown }
    val parsed = parse(text)

    fun commit() {
        if (parsed != null && format(parsed) != shown) onCommit(parsed)
        else if (parsed == null) text = shown
    }

    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        singleLine = singleLine,
        enabled = enabled,
        isError = parsed == null,
        textStyle = MaterialTheme.typography.bodySmall,
        keyboardOptions = KeyboardOptions(imeAction = if (singleLine) ImeAction.Done else ImeAction.Default),
        keyboardActions = KeyboardActions(onDone = { commit() }),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged {
                if (focused && !it.isFocused) commit()
                focused = it.isFocused
            }
            .onPreviewKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    it.key == Key.Escape -> {
                        text = shown
                        true
                    }
                    singleLine && (it.key == Key.Enter || it.key == Key.NumPadEnter) -> {
                        commit()
                        true
                    }
                    else -> false
                }
            },
    )
}

/** mm 입력칸. 소수 둘째 자리까지. */
@Composable
fun LengthField(label: String, value: Length, onCommit: (Length) -> Unit, modifier: Modifier = Modifier, min: Double? = null) {
    CommitField(
        label, value,
        format = { fmt(it.mm) },
        parse = { t -> parseMm(t)?.takeIf { min == null || it >= min }?.let(Length::mm) },
        onCommit = onCommit, modifier = modifier,
    )
}

@Composable
fun TextCommitField(label: String, value: String, onCommit: (String) -> Unit, modifier: Modifier = Modifier, singleLine: Boolean = true) {
    CommitField(label, value, format = { it }, parse = { it }, onCommit = onCommit, modifier = modifier, singleLine = singleLine)
}
