package com.hayoung.coffeebench.core

/** 1단계용 예시 부품. 치수는 대표값이며 2단계 부품 라이브러리에서 대체된다. */
data class PartTemplate(val name: String, val size: Size3)

object ExampleParts {
    val all: List<PartTemplate> = listOf(
        PartTemplate("신용카드", Size3(Calibration.CARD_WIDTH, Calibration.CARD_HEIGHT, Length.mm(0.76))),
        PartTemplate("Arduino Nano", Size3.mm(45.0, 18.0, 8.0)),
        PartTemplate("Raspberry Pi Pico", Size3.mm(51.0, 21.0, 3.9)),
        PartTemplate("18650 셀", Size3.mm(65.0, 18.4, 18.4)),
        PartTemplate("하프 브레드보드", Size3.mm(82.5, 54.5, 8.5)),
    )
}
