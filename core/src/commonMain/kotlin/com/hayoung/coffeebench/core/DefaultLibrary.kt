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
        parametric = Parametric(listOf(ParamDef.IntParam("count", "LED 개수", 1..1000, 10))) { base, v ->
            val n = v.int("count")
            base.copy(
                name = "${base.name} ${n}개",
                size = base.size.copy(w = Length.mm(pitchMm) * n),
                weight = base.weight?.let { Weight(it.centiGram * n) },
            )
        },
    )

    // ---------- 전선 색 ----------

    private val WIRE_COLORS = listOf(
        ParamDef.Choice("red", "빨강") to Rgb(0xD32F2F),
        ParamDef.Choice("black", "검정") to Rgb(0x212121),
        ParamDef.Choice("yellow", "노랑") to Rgb(0xFBC02D),
        ParamDef.Choice("green", "초록") to Rgb(0x388E3C),
        ParamDef.Choice("blue", "파랑") to Rgb(0x1976D2),
        ParamDef.Choice("white", "흰색") to Rgb(0xF5F5F5),
        ParamDef.Choice("orange", "주황") to Rgb(0xF57C00),
        ParamDef.Choice("brown", "갈색") to Rgb(0x6D4C41),
        ParamDef.Choice("purple", "보라") to Rgb(0x7B1FA2),
        ParamDef.Choice("gray", "회색") to Rgb(0x9E9E9E),
    )

    private fun wireColorParam(default: String) = ParamDef.ChoiceParam("color", "색", WIRE_COLORS.map { it.first }, default)

    private fun wireColor(v: ParamValues) = WIRE_COLORS.first { it.first.id == v.choice("color") }

    // ---------- 판자 ----------

    private val plank = LibraryItem(
        id = "builtin:plank",
        spec = PartSpec("판자", Size3.mm(100.0, 60.0, 3.0), tags = listOf("기구", "판자"), notes = "재질의 밀도로 무게를 계산한다(대표 밀도)."),
        builtIn = true,
        parametric = Parametric(
            listOf(
                ParamDef.ChoiceParam("material", "재질", Materials.all.map { ParamDef.Choice(it.id, "${it.label} (${fmtNumber(it.densityGPerCm3)} g/cm³)") }, "plywood"),
                ParamDef.NumberParam("w", "가로 (mm)", 1.0, 2000.0, 100.0),
                ParamDef.NumberParam("h", "세로 (mm)", 1.0, 2000.0, 60.0),
                ParamDef.NumberParam("t", "두께 (mm)", 0.1, 100.0, 3.0),
            ),
        ) { base, v ->
            val m = Materials.byId(v.choice("material"))!!
            val size = Size3.mm(v.number("w"), v.number("h"), v.number("t"))
            base.copy(
                name = "${m.label} 판 ${fmtNumber(v.number("w"))}×${fmtNumber(v.number("h"))}×${fmtNumber(v.number("t"))}",
                size = size,
                color = m.color,
                weight = Materials.weightOf(size, m),
                props = base.props + (Props.MATERIAL to m.id),
            )
        },
    )

    // ---------- LED ----------

    /** 색, 표시 색, 대표 순방향 전압(V). 초록은 고휘도(InGaN) 기준. */
    private val LED_COLORS = listOf(
        Triple(ParamDef.Choice("red", "빨강"), Rgb(0xE53935), 2.0),
        Triple(ParamDef.Choice("orange", "주황"), Rgb(0xFB8C00), 2.0),
        Triple(ParamDef.Choice("yellow", "노랑"), Rgb(0xFDD835), 2.1),
        Triple(ParamDef.Choice("green", "초록"), Rgb(0x43A047), 3.0),
        Triple(ParamDef.Choice("blue", "파랑"), Rgb(0x1E88E5), 3.0),
        Triple(ParamDef.Choice("white", "흰색"), Rgb(0xF5F5F5), 3.0),
    )

    private fun led(slug: String, name: String, w: Double, d: Double, grams: Double) = item(
        slug, name, w, w, d, grams, listOf("LED", "출력"), LED,
        notes = "위에서 본 플랜지 지름 기준 상자. 순방향 전압은 색별 대표값(3단계 저항 검사에 사용)",
        parametric = Parametric(listOf(ParamDef.ChoiceParam("color", "색", LED_COLORS.map { it.first }, "red"))) { base, v ->
            val (c, rgb, vf) = LED_COLORS.first { it.first.id == v.choice("color") }
            base.copy(
                name = "${base.name} ${c.label}",
                color = rgb,
                props = base.props + (Props.LED_COLOR to c.id) + (Props.LED_VF to fmtNumber(vf)),
            )
        },
    )

    // ---------- 저항 ----------

    private val resistor = item(
        "resistor-quarter", "저항 1/4W", 6.3, 2.4, 2.4, 0.2, listOf("수동 소자", "저항"), Rgb(0xD7CCC8),
        notes = "축방향 몸체 기준(리드 제외). 저항값은 3단계 LED 저항 검사에 사용",
        parametric = Parametric(
            listOf(
                ParamDef.NumberParam(
                    "ohm", "저항값 (예: 220, 4.7k, 1M)", 0.0, 1e9, 220.0,
                    suggestions = Ohms.e12.map(Ohms::format), parser = Ohms::parse,
                ),
            ),
        ) { base, v ->
            val ohm = v.number("ohm")
            base.copy(name = "저항 ${Ohms.format(ohm)}", props = base.props + (Props.RESISTANCE to fmtNumber(ohm)))
        },
    )

    // ---------- 점퍼·전선 ----------

    private val JUMPER_ENDS = listOf(ParamDef.Choice("mm", "수-수"), ParamDef.Choice("mf", "수-암"), ParamDef.Choice("ff", "암-암"))

    private val dupont = item(
        "jumper-dupont", "듀폰 점퍼", 200.0, 2.54, 2.54, 1.0, listOf("배선", "점퍼"), Rgb(0x9E9E9E),
        notes = "길이 × 커넥터 하우징(2.54mm 사각) 상자. 무게는 20cm 기준 대표값을 길이에 비례해 계산. 두 끝을 핀에 잇는 연결은 3단계",
        parametric = Parametric(
            listOf(
                ParamDef.ChoiceParam("length", "길이", listOf(ParamDef.Choice("100", "10cm"), ParamDef.Choice("200", "20cm"), ParamDef.Choice("300", "30cm")), "200"),
                ParamDef.ChoiceParam("ends", "양 끝", JUMPER_ENDS, "mm"),
                wireColorParam("red"),
            ),
        ) { base, v ->
            val len = v.choice("length").toDouble()
            val ends = JUMPER_ENDS.first { it.id == v.choice("ends") }
            val (c, rgb) = wireColor(v)
            base.copy(
                name = "듀폰 점퍼 ${ends.label} ${fmtNumber(len / 10)}cm ${c.label}",
                size = base.size.copy(w = Length.mm(len)),
                color = rgb,
                weight = Weight.g(1.0 * len / 200),
                props = base.props + (Props.JUMPER_ENDS to ends.id),
            )
        },
    )

    private val solidJumper = item(
        "jumper-solid", "브레드보드 단선 점퍼", 2.54, 0.64, 2.0, 0.05, listOf("배선", "점퍼", "브레드보드"), Rgb(0x9E9E9E),
        notes = "구멍 간격(2.54mm) 칸 수만큼의 길이, 22AWG 단선 기준",
        parametric = Parametric(listOf(ParamDef.IntParam("span", "칸 수 (2.54mm 단위)", 1..60, 4), wireColorParam("yellow"))) { base, v ->
            val n = v.int("span")
            val (c, rgb) = wireColor(v)
            base.copy(
                name = "단선 점퍼 ${n}칸 ${c.label}",
                size = base.size.copy(w = Length.mm(2.54 * n)),
                color = rgb,
                weight = Weight.g(0.03 + 0.003 * 2.54 * n),
                props = base.props + (Props.WIRE_AWG to "22"),
            )
        },
    )

    /** AWG, 피복 포함 바깥지름(mm), 미터당 무게(g) 대표값(실리콘 피복 연선). */
    private val AWG = listOf(
        Triple("22", 1.6, 5.0), Triple("24", 1.4, 3.3), Triple("26", 1.2, 2.3), Triple("28", 1.0, 1.5), Triple("30", 0.5, 0.8),
    )

    private val wire = item(
        "wire-awg", "전선", 100.0, 1.4, 1.4, 0.3, listOf("배선", "전선"), Rgb(0x9E9E9E),
        notes = "길이 × 바깥지름 상자. 바깥지름과 무게는 실리콘 피복 연선 대표값(30AWG는 랩핑 와이어)",
        parametric = Parametric(
            listOf(
                ParamDef.ChoiceParam("awg", "굵기", AWG.map { ParamDef.Choice(it.first, "${it.first} AWG (지름 약 ${fmtNumber(it.second)}mm)") }, "24"),
                ParamDef.NumberParam("length", "길이 (mm)", 1.0, 5000.0, 100.0),
                wireColorParam("red"),
            ),
        ) { base, v ->
            val (awg, od, gpm) = AWG.first { it.first == v.choice("awg") }
            val len = v.number("length")
            val (c, rgb) = wireColor(v)
            base.copy(
                name = "전선 ${awg}AWG ${fmtNumber(len)}mm ${c.label}",
                size = Size3.mm(len, od, od),
                color = rgb,
                weight = Weight.g(gpm * len / 1000),
                props = base.props + (Props.WIRE_AWG to awg),
            )
        },
    )

    val items: List<LibraryItem> = listOf(
        // 보드·모듈
        item("arduino-uno", "Arduino Uno R3", 68.6, 53.4, 15.0, 25.0, listOf("보드", "Arduino"), BOARD, manufacturer = "Arduino"),
        item("arduino-nano", "Arduino Nano", 45.0, 18.0, 8.0, 7.0, listOf("보드", "Arduino"), BOARD, manufacturer = "Arduino"),
        item("arduino-pro-mini", "Arduino Pro Mini", 33.0, 18.0, 4.0, 2.0, listOf("보드", "Arduino"), BOARD),
        item("esp32-devkitc", "ESP32-DevKitC V4 (WROOM-32D)", 54.4, 27.9, 10.0, 10.0, listOf("보드", "ESP32", "WiFi"), BOARD, manufacturer = "Espressif", notes = "38핀. $NOTE_TYPICAL"),
        item("esp32-c3-supermini", "ESP32-C3 SuperMini", 22.5, 18.0, 4.5, 2.0, listOf("보드", "ESP32", "WiFi"), BOARD),
        item("rpi-pico", "Raspberry Pi Pico", 51.0, 21.0, 3.9, 3.0, listOf("보드", "RP2040"), BOARD, manufacturer = "Raspberry Pi"),
        item("rpi-zero-2w", "Raspberry Pi Zero 2 W", 65.0, 30.0, 5.0, 11.0, listOf("보드", "Raspberry Pi", "WiFi"), BOARD, manufacturer = "Raspberry Pi"),
        item("breadboard-170", "미니 브레드보드 170홀", 47.0, 35.0, 8.5, 8.0, listOf("시제품", "브레드보드"), PROTO),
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

        // 배터리 홀더 추가분
        item("holder-18650-2", "18650 홀더 2구", 77.0, 41.0, 20.0, 13.0, listOf("배터리", "홀더"), POWER),
        item("holder-aa-3", "AA 홀더 3구", 58.0, 47.0, 15.0, 12.0, listOf("배터리", "홀더"), POWER),
        item("holder-aa-4", "AA 홀더 4구", 62.0, 58.0, 15.0, 15.0, listOf("배터리", "홀더"), POWER, notes = "4개 나란히 놓는 평판형. $NOTE_TYPICAL"),
        item("holder-aaa-3", "AAA 홀더 3구", 50.0, 36.0, 12.0, 8.0, listOf("배터리", "홀더"), POWER),
        item("holder-cr2032", "CR2032 홀더", 25.0, 21.0, 5.5, 1.0, listOf("배터리", "홀더", "코인셀"), POWER),

        // 입력 모듈
        item("joystick-ky023", "조이스틱 모듈 (KY-023)", 34.0, 26.0, 32.0, 10.0, listOf("입력", "조이스틱"), IO, notes = "높이는 스틱 포함. $NOTE_TYPICAL"),

        // 수동 소자·LED
        resistor,
        led("led-5mm", "LED 5mm", 5.8, 8.6, 0.3),
        led("led-3mm", "LED 3mm", 3.9, 5.3, 0.2),

        // 배선
        dupont,
        solidJumper,
        wire,

        // 기구
        plank,

        // 기타
        item("id-card", "신용카드 (보정 확인용)", 85.6, 53.98, 0.76, 5.0, listOf("기타", "보정"), PROTO, notes = "ISO/IEC 7810 ID-1 규격 치수"),
    )
}
