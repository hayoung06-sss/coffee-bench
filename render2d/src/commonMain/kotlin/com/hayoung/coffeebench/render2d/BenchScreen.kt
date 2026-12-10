package com.hayoung.coffeebench.render2d

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hayoung.coffeebench.core.Length

/** 데스크톱·모바일 공용 진입 화면. 1단계에서 실제 작업대 캔버스로 바뀐다. */
@Composable
fun BenchScreen() {
    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            Box(contentAlignment = Alignment.Center) {
                Text("CoffeeBench — 카드 가로 ${Length.mm(85.6)}")
            }
        }
    }
}
