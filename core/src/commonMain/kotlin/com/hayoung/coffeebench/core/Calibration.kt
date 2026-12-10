package com.hayoung.coffeebench.core

/**
 * 화면 보정값: 실제 1mm가 화면 몇 픽셀인지.
 */
data class Calibration(val pxPerMm: Double) {
    init {
        require(pxPerMm > 0 && pxPerMm.isFinite()) { "pxPerMm must be positive: $pxPerMm" }
    }

    companion object {
        /** ISO/IEC 7810 ID-1 (신용카드) 크기. */
        val CARD_WIDTH: Length = Length.mm(85.6)
        val CARD_HEIGHT: Length = Length.mm(53.98)

        /** 화면에서 카드 가로가 [cardWidthPx]일 때 실물과 겹쳤다. */
        fun fromCard(cardWidthPx: Double) = Calibration(cardWidthPx / CARD_WIDTH.mm)

        /** 화면에 [linePx] 길이로 그린 선을 자로 재니 [measured]였다. */
        fun fromRuler(linePx: Double, measured: Length): Calibration {
            require(measured.centiMm > 0) { "measured length must be positive" }
            return Calibration(linePx / measured.mm)
        }
    }
}
