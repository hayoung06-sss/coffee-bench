package com.hayoung.coffeebench.core

/**
 * 앱에 내장된 기본 부품(읽기 전용).
 *
 * 치수(가로×세로×높이, mm)와 무게는 데이터시트·판매처 표기의 대표값이다. 클론·제조사마다 다르므로
 * 정밀하게 맞춰야 하면 실물을 재서 인스펙터에서 고친 뒤 개인 라이브러리에 저장한다.
 * 원통(배터리·부저)과 링(WS2812B)은 위에서 본 외곽을 감싸는 상자로 근사한다.
 */
object DefaultLibrary {
    private const val NOTE_TYPICAL = "대표값. 실물과 다를 수 있음"

    private val BOARD = Rgb(0x1565C0)
    private val MODULE = Rgb(0x2E7D32)
    private val LED = Rgb(0xF9A825)
    private val POWER = Rgb(0xE65100)
    private val IO = Rgb(0x546E7A)
    private val PROTO = Rgb(0xBDBDBD)

    private fun item(
        slug: String,
        name: String,
        w: Double, h: Double, d: Double,
        grams: Double?,
        tags: List<String>,
        color: Rgb,
        notes: String = NOTE_TYPICAL,
        manufacturer: String = "",
        parametric: Parametric? = null,
    ) = LibraryItem(
        id = "builtin:$slug",
        spec = PartSpec(
            name = name,
            size = Size3.mm(w, h, d),
            tags = tags,
            color = color,
            weight = grams?.let(Weight::g),
            manufacturer = manufacturer,
            notes = notes,
        ),
        builtIn = true,
        parametric = parametric,
    )

    private fun strip(slug: String, name: String, pitchMm: Double, width: Double, gramsPerLed: Double) = item(
        slug, name, pitchMm, width, 2.5, gramsPerLed, listOf("LED", "WS2812B", "스트립"), LED,
        notes = "놓을 때 LED 개수를 입력하면 길이 = 개수 × ${pitchMm}mm. 무게는 LED 1개당 대표값",
        parametric = Parametric.LedStrip(Length.mm(pitchMm)),
    )

    val items: List<LibraryItem> = listOf(
        // 보드·모듈
        item("arduino-uno", "Arduino Uno R3", 68.6, 53.4, 15.0, 25.0, listOf("보드", "Arduino"), BOARD, manufacturer = "Arduino"),
        item("arduino-nano", "Arduino Nano", 45.0, 18.0, 8.0, 7.0, listOf("보드", "Arduino"), BOARD, manufacturer = "Arduino"),
        item("arduino-pro-mini", "Arduino Pro Mini", 33.0, 18.0, 4.0, 2.0, listOf("보드", "Arduino"), BOARD),
        item("esp32-devkitc", "ESP32 DevKitC (38핀)", 54.4, 27.9, 10.0, 10.0, listOf("보드", "ESP32", "WiFi"), BOARD, manufacturer = "Espressif"),
        item("esp32-c3-supermini", "ESP32-C3 SuperMini", 22.5, 18.0, 4.5, 2.0, listOf("보드", "ESP32", "WiFi"), BOARD),
        item("rpi-pico", "Raspberry Pi Pico", 51.0, 21.0, 3.9, 3.0, listOf("보드", "RP2040"), BOARD, manufacturer = "Raspberry Pi"),
        item("rpi-zero-2w", "Raspberry Pi Zero 2 W", 65.0, 30.0, 5.0, 11.0, listOf("보드", "Raspberry Pi", "WiFi"), BOARD, manufacturer = "Raspberry Pi"),
        item("breadboard-400", "브레드보드 400홀 (하프)", 82.5, 54.5, 8.5, 30.0, listOf("시제품", "브레드보드"), PROTO),
        item("breadboard-830", "브레드보드 830홀 (풀)", 165.0, 54.5, 8.5, 60.0, listOf("시제품", "브레드보드"), PROTO),
        item("perfboard-5x7", "만능기판 5×7cm", 70.0, 50.0, 1.6, 7.0, listOf("시제품", "만능기판"), PROTO),
        item("perfboard-7x9", "만능기판 7×9cm", 90.0, 70.0, 1.6, 12.0, listOf("시제품", "만능기판"), PROTO),

        // WS2812B
        item("ws2812b-5050", "WS2812B 단품 (5050)", 5.0, 5.0, 1.6, 0.1, listOf("LED", "WS2812B"), LED),
        item("ws2812b-ring-8", "WS2812B 링 8 LED", 32.0, 32.0, 3.6, 2.0, listOf("LED", "WS2812B", "링"), LED, notes = "바깥지름 기준 상자. $NOTE_TYPICAL"),
        item("ws2812b-ring-12", "WS2812B 링 12 LED", 37.0, 37.0, 3.6, 2.5, listOf("LED", "WS2812B", "링"), LED, notes = "바깥지름 37, 안지름 23. $NOTE_TYPICAL"),
        item("ws2812b-ring-16", "WS2812B 링 16 LED", 44.5, 44.5, 3.6, 3.0, listOf("LED", "WS2812B", "링"), LED, notes = "바깥지름 44.5, 안지름 31.75. $NOTE_TYPICAL"),
        item("ws2812b-ring-24", "WS2812B 링 24 LED", 66.0, 66.0, 3.6, 6.0, listOf("LED", "WS2812B", "링"), LED, notes = "바깥지름 66, 안지름 52.3. $NOTE_TYPICAL"),
        strip("ws2812b-strip-30", "WS2812B 스트립 30/m", 33.33, 10.0, 0.6),
        strip("ws2812b-strip-60", "WS2812B 스트립 60/m", 16.67, 10.0, 0.35),
        strip("ws2812b-strip-144", "WS2812B 스트립 144/m", 6.94, 12.0, 0.25),

        // 배터리·전원
        item("cell-18650", "18650 셀", 65.0, 18.4, 18.4, 46.0, listOf("배터리", "리튬이온"), POWER, notes = "누운 원통. $NOTE_TYPICAL"),
        item("cell-21700", "21700 셀", 70.0, 21.0, 21.0, 70.0, listOf("배터리", "리튬이온"), POWER, notes = "누운 원통. $NOTE_TYPICAL"),
        item("cell-aa", "AA 건전지", 50.5, 14.5, 14.5, 23.0, listOf("배터리"), POWER, notes = "누운 원통, 알칼라인 무게. $NOTE_TYPICAL"),
        item("cell-aaa", "AAA 건전지", 44.5, 10.5, 10.5, 11.5, listOf("배터리"), POWER, notes = "누운 원통, 알칼라인 무게. $NOTE_TYPICAL"),
        item("cr2032", "CR2032 코인셀", 20.0, 20.0, 3.2, 3.0, listOf("배터리", "코인셀"), POWER),
        item("lipo-503035", "LiPo 503035 (500mAh)", 35.0, 30.0, 5.0, 10.0, listOf("배터리", "LiPo"), POWER),
        item("lipo-103450", "LiPo 103450 (2000mAh)", 50.0, 34.0, 10.0, 38.0, listOf("배터리", "LiPo"), POWER),
        item("holder-18650-1", "18650 홀더 1구", 77.0, 21.0, 19.0, 6.0, listOf("배터리", "홀더"), POWER),
        item("holder-aa-2", "AA 홀더 2구", 58.0, 31.0, 15.0, 8.0, listOf("배터리", "홀더"), POWER),
        item("tp4056-usbc", "TP4056 충전 모듈 (USB-C)", 28.0, 17.0, 5.0, 2.0, listOf("전원", "충전"), MODULE),
        item("mt3608", "MT3608 승압 모듈", 36.0, 17.0, 6.0, 3.0, listOf("전원", "승압"), MODULE),
        item("lm2596", "LM2596 감압 모듈", 43.0, 21.0, 14.0, 10.0, listOf("전원", "감압"), MODULE),

        // 입출력
        item("tact-6x6", "택트 스위치 6×6", 6.0, 6.0, 5.0, 0.3, listOf("입력", "스위치"), IO),
        item("tact-12x12", "택트 스위치 12×12", 12.0, 12.0, 7.3, 1.0, listOf("입력", "스위치"), IO),
        item("slide-ss12d00", "슬라이드 스위치 SS12D00", 8.6, 3.6, 3.5, 0.5, listOf("입력", "스위치"), IO, notes = "몸체 기준, 레버 제외. $NOTE_TYPICAL"),
        item("oled-096", "OLED 0.96\" (I2C)", 27.3, 27.8, 3.7, 3.0, listOf("출력", "디스플레이"), IO),
        item("buzzer-12", "능동 부저 12mm", 12.0, 12.0, 9.5, 2.0, listOf("출력", "소리"), IO, notes = "원통. $NOTE_TYPICAL"),
        item("servo-sg90", "마이크로 서보 SG90", 32.2, 12.2, 22.7, 9.0, listOf("출력", "모터"), IO, notes = "고정 날개 포함 외곽, 혼 제외. $NOTE_TYPICAL"),
        item("usbc-breakout", "USB-C 브레이크아웃", 14.0, 10.0, 3.5, 0.6, listOf("전원", "커넥터"), IO),

        // 기타
        item("id-card", "신용카드 (보정 확인용)", 85.6, 53.98, 0.76, 5.0, listOf("기타", "보정"), PROTO, notes = "ISO/IEC 7810 ID-1 규격 치수"),
    )
}
