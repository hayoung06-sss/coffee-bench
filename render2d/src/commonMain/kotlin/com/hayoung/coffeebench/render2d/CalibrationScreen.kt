package com.hayoung.coffeebench.render2d

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.hayoung.coffeebench.core.Calibration
import com.hayoung.coffeebench.core.Length

private enum class CalibrationMode { Card, Ruler }

private const val MIN_CARD_PX = 80f
private const val MAX_CARD_PX = 2400f
private const val MARGIN_PX = 24f

/**
 * 화면 보정. 카드 맞추기(기본) 또는 자로 재기.
 * 모든 도형은 px 단위로 그려서 보정값과 무관하게 크기가 정해진다.
 */
@Composable
fun CalibrationScreen(currentPxPerMm: Double, onApply: (Calibration) -> Unit, onCancel: () -> Unit) {
    var mode by remember { mutableStateOf(CalibrationMode.Card) }
    var cardPx by remember {
        mutableFloatStateOf((currentPxPerMm * Calibration.CARD_WIDTH.mm).toFloat().coerceIn(MIN_CARD_PX, MAX_CARD_PX))
    }
    var areaWidth by remember { mutableFloatStateOf(0f) }
    // 자로 재기: 선 길이는 모드에 들어갈 때 한 번 정한다(재는 도중 바뀌면 안 됨).
    var rulerPx by remember { mutableFloatStateOf(0f) }
    var measured by remember { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("화면 보정", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.width(16.dp))
            FilterChip(mode == CalibrationMode.Card, { mode = CalibrationMode.Card }, label = { Text("카드 맞추기") })
            FilterChip(
                mode == CalibrationMode.Ruler,
                {
                    mode = CalibrationMode.Ruler
                    rulerPx = 0f
                },
                label = { Text("자로 재기") },
            )
        }

        when (mode) {
            CalibrationMode.Card -> {
                Text(
                    "신용카드(또는 같은 크기의 카드)를 화면에 대고, 아래 사각형의 왼쪽 위 모서리에 맞춘 뒤 " +
                        "슬라이더나 사각형 드래그로 크기를 조절해 카드와 정확히 겹치게 하세요.",
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(-1f, -0.1f, 0.1f, 1f).forEach { d ->
                        OutlinedButton(onClick = { cardPx = (cardPx + d).coerceIn(MIN_CARD_PX, MAX_CARD_PX) }) {
                            Text(if (d > 0) "+${d}px" else "${d}px")
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text("카드 가로 ${fmt3(cardPx.toDouble())} px → ${fmt3(cardPx / Calibration.CARD_WIDTH.mm)} px/mm")
                }
                Slider(
                    value = cardPx,
                    onValueChange = { cardPx = it },
                    valueRange = MIN_CARD_PX..MAX_CARD_PX,
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Canvas(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures { _, dx ->
                                    cardPx = (cardPx + dx).coerceIn(MIN_CARD_PX, MAX_CARD_PX)
                                }
                            },
                    ) {
                        val ratio = (Calibration.CARD_HEIGHT.mm / Calibration.CARD_WIDTH.mm).toFloat()
                        val topLeft = Offset(MARGIN_PX, MARGIN_PX)
                        drawRect(colors.primaryContainer.copy(alpha = 0.4f), topLeft, Size(cardPx, cardPx * ratio))
                        drawRect(colors.primary, topLeft, Size(cardPx, cardPx * ratio), style = Stroke(1f))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onApply(Calibration.fromCard(cardPx.toDouble())) }) { Text("적용") }
                    TextButton(onClick = onCancel) { Text("취소") }
                }
            }

            CalibrationMode.Ruler -> {
                Text(
                    "아래 선의 양 끝 눈금 사이 길이를 자로 재서 mm로 입력하세요. " +
                        "길게 잴수록 정확합니다.",
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .onSizeChanged { areaWidth = it.width.toFloat() },
                ) {
                    if (rulerPx == 0f && areaWidth > 0f) {
                        // 현재 추정으로 150mm, 화면 폭이 모자라면 폭에 맞춘다. 정수 px로 그려 끝이 흐려지지 않게 한다.
                        rulerPx = minOf((currentPxPerMm * 150).toFloat(), areaWidth - 2 * MARGIN_PX).toInt().toFloat()
                    }
                    Canvas(Modifier.fillMaxSize()) {
                        if (rulerPx <= 0f) return@Canvas
                        val y = 60f
                        val start = Offset(MARGIN_PX, y)
                        val end = Offset(MARGIN_PX + rulerPx, y)
                        drawLine(colors.onSurface, start, end, 1f)
                        drawLine(colors.onSurface, start - Offset(0f, 20f), start + Offset(0f, 20f), 1f)
                        drawLine(colors.onSurface, end - Offset(0f, 20f), end + Offset(0f, 20f), 1f)
                    }
                }
                val value = parseMm(measured)
                OutlinedTextField(
                    measured,
                    { measured = it },
                    label = { Text("잰 길이 (mm)") },
                    singleLine = true,
                    isError = measured.isNotEmpty() && (value == null || value < 1.0),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = value != null && value >= 1.0 && rulerPx > 0f,
                        onClick = { onApply(Calibration.fromRuler(rulerPx.toDouble(), Length.mm(value!!))) },
                    ) { Text("적용") }
                    TextButton(onClick = onCancel) { Text("취소") }
                }
            }
        }
    }
}
