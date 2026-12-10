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

    // ---------- 핀 도우미 ----------

    private const val PITCH = 2.54

    private val GPIO33 = PinRole.Gpio(3.6, 3.3)
    private val GPIO5 = PinRole.Gpio(5.5, 5.0)
    private val WS_VDD = PinRole.PowerIn(3.5, 5.3)
    private val WS_DIN = PinRole.SignalIn(5.3, 0.7)

    private fun pin(id: String, name: String, x: Double, y: Double, role: PinRole) =
        PinDef(id, name, Length.mm(x), Length.mm(y), role)

    /** [total] 길이 안에 [n]개를 2.54mm 간격으로 가운데 맞출 때 첫 위치. */
    private fun centered(total: Double, n: Int) = (total - (n - 1) * PITCH) / 2

    /** 가로 방향 핀 줄. id = [prefix] + 번호(1부터). */
    private fun hRow(prefix: String, names: List<String>, x0: Double, y: Double, role: (String) -> PinRole) =
        names.mapIndexed { i, n -> pin("$prefix${i + 1}", n, x0 + PITCH * i, y, role(n)) }

    /** 세로 방향 핀 줄. id = [prefix] + 번호(1부터). */
    private fun vRow(prefix: String, names: List<String>, x: Double, y0: Double, role: (String) -> PinRole) =
        names.mapIndexed { i, n -> pin("$prefix${i + 1}", n, x, y0 + PITCH * i, role(n)) }

    /** 긴 변 두 줄 헤더(DIP형 보드). 위 줄 [top], 아래 줄 [bottom], 줄 간격 [rowSpacing]. */
    private fun dualRow(w: Double, h: Double, rowSpacing: Double, top: List<String>, bottom: List<String>, role: (String) -> PinRole): List<PinDef> {
        val y0 = (h - rowSpacing) / 2
        return hRow("T", top, centered(w, top.size), y0, role) + hRow("B", bottom, centered(w, bottom.size), y0 + rowSpacing, role)
    }

    private fun esp32Role(n: String): PinRole = when {
        n == "3V3" -> PinRole.PowerOut(3.3)
        n == "5V" -> PinRole.PowerIn(4.4, 6.0)
        n == "GND" -> PinRole.Ground
        n == "EN" -> PinRole.SignalIn(3.6)
        n in setOf("SD0", "SD1", "SD2", "SD3", "CMD", "CLK") -> PinRole.Passive
        else -> GPIO33
    }

    private fun avrRole(n: String): PinRole = when (n) {
        "5V" -> PinRole.PowerOut(5.0)
        "3V3" -> PinRole.PowerOut(3.3)
        "VIN" -> PinRole.PowerIn(7.0, 12.0)
        "RAW" -> PinRole.PowerIn(5.0, 12.0)
        "VCC" -> PinRole.PowerIn(3.35, 5.5)
        "GND" -> PinRole.Ground
        "RST", "RESET" -> PinRole.SignalIn(5.5)
        "AREF", "REF", "IOREF", "NC" -> PinRole.Passive
        else -> GPIO5
    }

    private fun rpiRole(n: String): PinRole = when (n) {
        "3V3", "3V3(OUT)" -> PinRole.PowerOut(3.3)
        "VBUS", "VSYS" -> PinRole.PowerIn(1.8, 5.5)
        "5V" -> PinRole.PowerIn(4.75, 5.25)
        "GND" -> PinRole.Ground
        "RUN" -> PinRole.SignalIn(3.6)
        "3V3_EN", "ADC_VREF" -> PinRole.Passive
        else -> GPIO33
    }

    private val esp32DevKitC = Electrical(
        dualRow(
            54.4, 27.9, 25.4,
            listOf("3V3", "EN", "VP", "VN", "IO34", "IO35", "IO32", "IO33", "IO25", "IO26", "IO27", "IO14", "IO12", "GND", "IO13", "SD2", "SD3", "CMD", "5V"),
            listOf("GND", "IO23", "IO22", "TX", "RX", "IO21", "GND", "IO19", "IO18", "IO5", "IO17", "IO16", "IO4", "IO0", "IO2", "IO15", "SD1", "SD0", "CLK"),
            ::esp32Role,
        ),
    )

    private val esp32C3SuperMini = Electrical(
        dualRow(
            22.5, 18.0, 15.24,
            listOf("5V", "GND", "3V3", "GPIO4", "GPIO3", "GPIO2", "GPIO1", "GPIO0"),
            listOf("GPIO5", "GPIO6", "GPIO7", "GPIO8", "GPIO9", "GPIO10", "GPIO20", "GPIO21"),
            ::esp32Role,
        ),
    )

    private val arduinoNano = Electrical(
        dualRow(
            45.0, 18.0, 15.24,
            listOf("D13", "3V3", "REF", "A0", "A1", "A2", "A3", "A4", "A5", "A6", "A7", "5V", "RST", "GND", "VIN"),
            listOf("D12", "D11", "D10", "D9", "D8", "D7", "D6", "D5", "D4", "D3", "D2", "GND", "RST", "RX0", "TX1"),
            ::avrRole,
        ),
    )

    private val arduinoProMini = Electrical(
        dualRow(
            33.0, 18.0, 15.24,
            listOf("TXO", "RXI", "RST", "GND", "D2", "D3", "D4", "D5", "D6", "D7", "D8", "D9"),
            listOf("RAW", "GND", "RST", "VCC", "A3", "A2", "A1", "A0", "D13", "D12", "D11", "D10"),
            ::avrRole,
        ),
    )

    /** Uno R3: 위쪽 디지털 헤더(10+8), 아래쪽 전원(8)·아날로그(6). x 위치는 근사. */
    private val arduinoUno = Electrical(
        hRow("D", listOf("SCL", "SDA", "AREF", "GND", "D13", "D12", "D11", "D10", "D9", "D8"), 18.0, 2.54, ::avrRole) +
            hRow("E", listOf("D7", "D6", "D5", "D4", "D3", "D2", "D1", "D0"), 18.0 + 10 * PITCH + 1.27, 2.54, ::avrRole) +
            hRow("P", listOf("NC", "IOREF", "RESET", "3V3", "5V", "GND", "GND", "VIN"), 27.9, 53.4 - 2.54, ::avrRole) +
            hRow("A", listOf("A0", "A1", "A2", "A3", "A4", "A5"), 27.9 + 9 * PITCH, 53.4 - 2.54, ::avrRole),
    )

    /** Pico: 1~20번은 한쪽 긴 변, 21~40번은 반대쪽(40번이 1번 맞은편). 줄 간격 17.78mm. */
    private val rpiPico: Electrical = run {
        val a = listOf("GP0", "GP1", "GND", "GP2", "GP3", "GP4", "GP5", "GND", "GP6", "GP7", "GP8", "GP9", "GND", "GP10", "GP11", "GP12", "GP13", "GND", "GP14", "GP15")
        val b = listOf("VBUS", "VSYS", "GND", "3V3_EN", "3V3(OUT)", "ADC_VREF", "GP28", "GND", "GP27", "GP26", "RUN", "GP22", "GND", "GP21", "GP20", "GP19", "GP18", "GND", "GP17", "GP16")
        val x0 = centered(51.0, 20)
        val y0 = (21.0 - 17.78) / 2
        Electrical(
            a.mapIndexed { i, n -> pin("${i + 1}", n, x0 + PITCH * i, y0 + 17.78, rpiRole(n)) } +
                b.mapIndexed { i, n -> pin("${40 - i}", n, x0 + PITCH * i, y0, rpiRole(n)) },
        )
    }

    /** Pi Zero 2 W 40핀 헤더(2×20). 홀수 번호 줄과 짝수 번호 줄. 위치는 근사. */
    private val rpiZero: Electrical = run {
        val names = listOf(
            "3V3", "5V", "GPIO2", "5V", "GPIO3", "GND", "GPIO4", "GPIO14", "GND", "GPIO15",
            "GPIO17", "GPIO18", "GPIO27", "GND", "GPIO22", "GPIO23", "3V3", "GPIO24", "GPIO10", "GND",
            "GPIO9", "GPIO25", "GPIO11", "GPIO8", "GND", "GPIO7", "ID_SD", "ID_SC", "GPIO5", "GND",
            "GPIO6", "GPIO12", "GPIO13", "GND", "GPIO19", "GPIO16", "GPIO26", "GPIO20", "GND", "GPIO21",
        )
        val x0 = centered(65.0, 20)
        Electrical(
            names.mapIndexed { i, n ->
                val col = i / 2
                val y = if (i % 2 == 0) 3.5 + PITCH / 2 else 3.5 - PITCH / 2
                pin("${i + 1}", n, x0 + PITCH * col, y, rpiRole(n))
            },
        )
    }

    /**
     * 브레드보드 구멍과 내부 연결. 가운데 영역은 열마다 a~e, f~j 다섯 구멍씩 이어지고(가운데 홈 7.62mm),
     * [railHoles]가 0보다 크면 위아래 긴 변에 전원 레일 두 줄씩(+/−, 다섯 구멍 묶음 사이 한 칸 띄움)을 둔다.
     */
    private fun breadboard(w: Double, h: Double, cols: Int, railHoles: Int): Electrical {
        val x0 = centered(w, cols)
        val rows = "abcdefghij"
        val rowY = DoubleArray(10)
        val railGap = 2 * PITCH
        val coreSpan = 8 * PITCH + 3 * PITCH
        val total = if (railHoles > 0) coreSpan + 2 * (PITCH + railGap) else coreSpan
        val top = (h - total) / 2 + if (railHoles > 0) PITCH + railGap else 0.0
        for (r in 0 until 10) rowY[r] = top + PITCH * r + if (r >= 5) 2 * PITCH else 0.0
        val pins = mutableListOf<PinDef>()
        val bridges = mutableListOf<Bridge>()
        for (c in 0 until cols) {
            for (r in 0 until 10) pins += pin("${rows[r]}${c + 1}", "${rows[r]}${c + 1}", x0 + PITCH * c, rowY[r], PinRole.Passive)
            bridges += Bridge((0 until 5).map { "${rows[it]}${c + 1}" })
            bridges += Bridge((5 until 10).map { "${rows[it]}${c + 1}" })
        }
        if (railHoles > 0) {
            val groups = railHoles / 5
            val span = groups * 6 - 1
            val offset = (cols - span) / 2
            val railCols = (offset until offset + span).filter { (it - offset) % 6 != 5 }
            val lines = listOf(
                "rail-top-minus" to top - railGap - PITCH,
                "rail-top-plus" to top - railGap,
                "rail-bottom-plus" to rowY[9] + railGap,
                "rail-bottom-minus" to rowY[9] + railGap + PITCH,
            )
            for ((line, y) in lines) {
                val ids = railCols.map { "$line-${it + 1}" }
                railCols.forEachIndexed { i, c -> pins += pin(ids[i], ids[i], x0 + PITCH * c, y, PinRole.Passive) }
                bridges += Bridge(ids)
            }
        }
        return Electrical(pins, bridges, acceptsInserts = true)
    }

    /** 전원 단자 두 개(+, −). */
    private fun twoTerminal(plusX: Double, plusY: Double, minusX: Double, minusY: Double, plus: PinRole) = Electrical(
        listOf(pin("+", "+", plusX, plusY, plus), pin("-", "−", minusX, minusY, PinRole.Ground)),
    )

    /** 낱개 셀: 긴 축 양 끝에 −(왼쪽), +(오른쪽). */
    private fun cell(w: Double, h: Double, volts: Double) = twoTerminal(w - 0.5, h / 2, 0.5, h / 2, PinRole.PowerOut(volts))

    /** 홀더·LiPo: 한쪽 끝에서 + / − 리드가 나온다. */
    private fun leads(w: Double, h: Double, volts: Double) =
        twoTerminal(w - 1.0, h / 2 - PITCH / 2, w - 1.0, h / 2 + PITCH / 2, PinRole.PowerOut(volts))

    private val BUTTON_STATES = PartStates("버튼", listOf(ParamDef.Choice("released", "떼짐"), ParamDef.Choice("pressed", "눌림")))

    /** 택트 스위치: 1-2, 3-4는 항상 이어지고, 누르면 1-3이 이어진다. */
    private fun tact(w: Double, legY0: Double, legY1: Double) = Electrical(
        listOf(
            pin("1", "1", 0.0, legY0, PinRole.Passive), pin("2", "2", w, legY0, PinRole.Passive),
            pin("3", "3", 0.0, legY1, PinRole.Passive), pin("4", "4", w, legY1, PinRole.Passive),
        ),
        listOf(Bridge(listOf("1", "2")), Bridge(listOf("3", "4")), Bridge(listOf("1", "3"), whenState = "pressed")),
        BUTTON_STATES,
    )

    private val slideSwitch = Electrical(
        listOf(
            pin("1", "1", 4.3 - PITCH, 1.8, PinRole.Passive),
            pin("COM", "COM", 4.3, 1.8, PinRole.Passive),
            pin("3", "3", 4.3 + PITCH, 1.8, PinRole.Passive),
        ),
        listOf(Bridge(listOf("COM", "1"), whenState = "a"), Bridge(listOf("COM", "3"), whenState = "b")),
        PartStates("위치", listOf(ParamDef.Choice("a", "A (COM-1)"), ParamDef.Choice("b", "B (COM-3)"))),
    )

    private val joystick = Electrical(
        vRow("", listOf("GND", "+5V", "VRx", "VRy", "SW"), 1.27, centered(26.0, 5)) { n ->
            when (n) {
                "GND" -> PinRole.Ground
                "+5V" -> PinRole.PowerIn(3.0, 5.5)
                else -> PinRole.Passive
            }
        }.map { it.copy(id = it.name) },
        listOf(Bridge(listOf("SW", "GND"), whenState = "pressed")),
        BUTTON_STATES,
    )

    private val ws5050 = Electrical(
        listOf(
            pin("VDD", "VDD", 0.5, 0.8, WS_VDD), pin("DOUT", "DOUT", 0.5, 4.2, PinRole.Passive),
            pin("GND", "GND", 4.5, 4.2, PinRole.Ground), pin("DIN", "DIN", 4.5, 0.8, WS_DIN),
        ),
    )

    /** 링: 아래쪽 바깥 가장자리 가까이 5V·GND·DIN·DOUT 패드. */
    private fun ring(d: Double) = Electrical(
        hRow("", listOf("5V", "GND", "DIN", "DOUT"), centered(d, 4), d - 2.0) { n ->
            when (n) {
                "5V" -> WS_VDD
                "GND" -> PinRole.Ground
                "DIN" -> WS_DIN
                else -> PinRole.Passive
            }
        }.map { it.copy(id = it.name) },
    )

    private fun module(vararg pins: PinDef) = Electrical(pins.toList())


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
        electrical: Electrical = Electrical.NONE,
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
            electrical = electrical,
        ),
        builtIn = true,
        parametric = parametric,
    )

    private fun strip(slug: String, name: String, pitchMm: Double, width: Double, gramsPerLed: Double) = item(
        slug, name, pitchMm, width, 2.5, gramsPerLed, listOf("LED", "WS2812B", "스트립"), LED,
        notes = "놓을 때 LED 개수를 입력하면 길이 = 개수 × ${pitchMm}mm. 무게는 LED 1개당 대표값. 양 끝에 5V·DIN/DOUT·GND 패드",
        electrical = stripElectrical(pitchMm, width),
        parametric = Parametric(listOf(ParamDef.IntParam("count", "LED 개수", 1..1000, 10))) { base, v ->
            val n = v.int("count")
            val len = pitchMm * n
            base.copy(
                name = "${base.name} ${n}개",
                size = base.size.copy(w = Length.mm(len)),
                weight = base.weight?.let { Weight(it.centiGram * n) },
                electrical = stripElectrical(len, width),
            )
        },
    )

    /** 스트립 양 끝 패드: 시작(x=0) 5V·DIN·GND, 끝(x=길이) 5V·DOUT·GND. 5V·GND는 스트립을 따라 이어진다. */
    private fun stripElectrical(lengthMm: Double, width: Double): Electrical {
        val ys = listOf(width * 0.2, width * 0.5, width * 0.8)
        val start = listOf(
            pin("S-5V", "5V", 0.0, ys[0], WS_VDD), pin("S-DIN", "DIN", 0.0, ys[1], WS_DIN), pin("S-GND", "GND", 0.0, ys[2], PinRole.Ground),
        )
        val end = listOf(
            pin("E-5V", "5V", lengthMm, ys[0], WS_VDD), pin("E-DOUT", "DOUT", lengthMm, ys[1], PinRole.Passive),
            pin("E-GND", "GND", lengthMm, ys[2], PinRole.Ground),
        )
        return Electrical(start + end, listOf(Bridge(listOf("S-5V", "E-5V")), Bridge(listOf("S-GND", "E-GND"))))
    }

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
        notes = "위에서 본 플랜지 지름 기준 상자. 순방향 전압은 색별 대표값(3단계 저항 검사에 사용). 다리 간격 2.54mm",
        electrical = Electrical(
            listOf(
                pin("A", "애노드(+)", w / 2 - PITCH / 2, w / 2, PinRole.LedAnode),
                pin("K", "캐소드(−)", w / 2 + PITCH / 2, w / 2, PinRole.LedCathode),
            ),
        ),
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
        notes = "축방향 몸체 기준(리드 제외). 핀은 몸체 양 끝. 저항값은 3단계 LED 저항 검사에 사용",
        electrical = Electrical(listOf(pin("1", "1", 0.0, 1.2, PinRole.Passive), pin("2", "2", 6.3, 1.2, PinRole.Passive))),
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

    val items: List<LibraryItem> = listOf(
        // 보드·모듈
        item("arduino-uno", "Arduino Uno R3", 68.6, 53.4, 15.0, 25.0, listOf("보드", "Arduino"), BOARD, manufacturer = "Arduino", notes = "헤더 위치는 근사. $NOTE_TYPICAL", electrical = arduinoUno),
        item("arduino-nano", "Arduino Nano", 45.0, 18.0, 8.0, 7.0, listOf("보드", "Arduino"), BOARD, manufacturer = "Arduino", electrical = arduinoNano),
        item("arduino-pro-mini", "Arduino Pro Mini", 33.0, 18.0, 4.0, 2.0, listOf("보드", "Arduino"), BOARD, electrical = arduinoProMini),
        item("esp32-devkitc", "ESP32-DevKitC V4 (WROOM-32D)", 54.4, 27.9, 10.0, 10.0, listOf("보드", "ESP32", "WiFi"), BOARD, manufacturer = "Espressif", notes = "38핀(J2·J3 19핀씩, 줄 간격 25.4mm). 5V 핀은 보드 레귤레이터 입력(USB 5V와 연결). $NOTE_TYPICAL", electrical = esp32DevKitC),
        item("esp32-c3-supermini", "ESP32-C3 SuperMini", 22.5, 18.0, 4.5, 2.0, listOf("보드", "ESP32", "WiFi"), BOARD, electrical = esp32C3SuperMini),
        item("rpi-pico", "Raspberry Pi Pico", 51.0, 21.0, 3.9, 3.0, listOf("보드", "RP2040"), BOARD, manufacturer = "Raspberry Pi", electrical = rpiPico),
        item("rpi-zero-2w", "Raspberry Pi Zero 2 W", 65.0, 30.0, 5.0, 11.0, listOf("보드", "Raspberry Pi", "WiFi"), BOARD, manufacturer = "Raspberry Pi", notes = "40핀 헤더만. 위치는 근사. $NOTE_TYPICAL", electrical = rpiZero),
        item("breadboard-170", "미니 브레드보드 170홀", 47.0, 35.0, 8.5, 8.0, listOf("시제품", "브레드보드"), PROTO, electrical = breadboard(47.0, 35.0, 17, 0)),
        item("breadboard-400", "브레드보드 400홀 (하프)", 82.5, 54.5, 8.5, 30.0, listOf("시제품", "브레드보드"), PROTO, electrical = breadboard(82.5, 54.5, 30, 25)),
        item("breadboard-830", "브레드보드 830홀 (풀)", 165.0, 54.5, 8.5, 60.0, listOf("시제품", "브레드보드"), PROTO, electrical = breadboard(165.0, 54.5, 63, 50)),
        item("perfboard-5x7", "만능기판 5×7cm", 70.0, 50.0, 1.6, 7.0, listOf("시제품", "만능기판"), PROTO),
        item("perfboard-7x9", "만능기판 7×9cm", 90.0, 70.0, 1.6, 12.0, listOf("시제품", "만능기판"), PROTO),

        // WS2812B
        item("ws2812b-5050", "WS2812B 단품 (5050)", 5.0, 5.0, 1.6, 0.1, listOf("LED", "WS2812B"), LED, electrical = ws5050),
        item("ws2812b-ring-8", "WS2812B 링 8 LED", 32.0, 32.0, 3.6, 2.0, listOf("LED", "WS2812B", "링"), LED, notes = "바깥지름 기준 상자. $NOTE_TYPICAL", electrical = ring(32.0)),
        item("ws2812b-ring-12", "WS2812B 링 12 LED", 37.0, 37.0, 3.6, 2.5, listOf("LED", "WS2812B", "링"), LED, notes = "바깥지름 37, 안지름 23. $NOTE_TYPICAL", electrical = ring(37.0)),
        item("ws2812b-ring-16", "WS2812B 링 16 LED", 44.5, 44.5, 3.6, 3.0, listOf("LED", "WS2812B", "링"), LED, notes = "바깥지름 44.5, 안지름 31.75. $NOTE_TYPICAL", electrical = ring(44.5)),
        item("ws2812b-ring-24", "WS2812B 링 24 LED", 66.0, 66.0, 3.6, 6.0, listOf("LED", "WS2812B", "링"), LED, notes = "바깥지름 66, 안지름 52.3. $NOTE_TYPICAL", electrical = ring(66.0)),
        strip("ws2812b-strip-30", "WS2812B 스트립 30/m", 33.33, 10.0, 0.6),
        strip("ws2812b-strip-60", "WS2812B 스트립 60/m", 16.67, 10.0, 0.35),
        strip("ws2812b-strip-144", "WS2812B 스트립 144/m", 6.94, 12.0, 0.25),

        // 배터리·전원
        item("cell-18650", "18650 셀", 65.0, 18.4, 18.4, 46.0, listOf("배터리", "리튬이온"), POWER, notes = "누운 원통. $NOTE_TYPICAL", electrical = cell(65.0, 18.4, 3.7)),
        item("cell-21700", "21700 셀", 70.0, 21.0, 21.0, 70.0, listOf("배터리", "리튬이온"), POWER, notes = "누운 원통. $NOTE_TYPICAL", electrical = cell(70.0, 21.0, 3.7)),
        item("cell-aa", "AA 건전지", 50.5, 14.5, 14.5, 23.0, listOf("배터리"), POWER, notes = "누운 원통, 알칼라인 무게. $NOTE_TYPICAL", electrical = cell(50.5, 14.5, 1.5)),
        item("cell-aaa", "AAA 건전지", 44.5, 10.5, 10.5, 11.5, listOf("배터리"), POWER, notes = "누운 원통, 알칼라인 무게. $NOTE_TYPICAL", electrical = cell(44.5, 10.5, 1.5)),
        item("cr2032", "CR2032 코인셀", 20.0, 20.0, 3.2, 3.0, listOf("배터리", "코인셀"), POWER, electrical = twoTerminal(10.0, 3.0, 10.0, 17.0, PinRole.PowerOut(3.0))),
        item("lipo-503035", "LiPo 503035 (500mAh)", 35.0, 30.0, 5.0, 10.0, listOf("배터리", "LiPo"), POWER, electrical = leads(35.0, 30.0, 3.7)),
        item("lipo-103450", "LiPo 103450 (2000mAh)", 50.0, 34.0, 10.0, 38.0, listOf("배터리", "LiPo"), POWER, electrical = leads(50.0, 34.0, 3.7)),
        item("holder-18650-1", "18650 홀더 1구", 77.0, 21.0, 19.0, 6.0, listOf("배터리", "홀더"), POWER, electrical = leads(77.0, 21.0, 3.7)),
        item("holder-aa-2", "AA 홀더 2구", 58.0, 31.0, 15.0, 8.0, listOf("배터리", "홀더"), POWER, electrical = leads(58.0, 31.0, 3.0)),
        item("tp4056-usbc", "TP4056 충전 모듈 (USB-C)", 28.0, 17.0, 5.0, 2.0, listOf("전원", "충전"), MODULE, electrical = module(pin("IN+", "IN+", 1.5, 3.5, PinRole.PowerIn(4.5, 5.5)), pin("IN-", "IN−", 1.5, 13.5, PinRole.Ground), pin("OUT+", "OUT+", 26.5, 2.0, PinRole.PowerOut(3.7)), pin("B+", "B+", 26.5, 6.5, PinRole.Passive), pin("B-", "B−", 26.5, 10.5, PinRole.Ground), pin("OUT-", "OUT−", 26.5, 15.0, PinRole.Ground))),
        item("mt3608", "MT3608 승압 모듈", 36.0, 17.0, 6.0, 3.0, listOf("전원", "승압"), MODULE, notes = "출력 전압은 가변저항으로 조절. 5V 기준. $NOTE_TYPICAL", electrical = module(pin("VIN-", "VIN−", 1.5, 2.5, PinRole.Ground), pin("VIN+", "VIN+", 1.5, 14.5, PinRole.PowerIn(2.0, 24.0)), pin("VOUT-", "VOUT−", 34.5, 2.5, PinRole.Ground), pin("VOUT+", "VOUT+", 34.5, 14.5, PinRole.PowerOut(5.0)))),
        item("lm2596", "LM2596 감압 모듈", 43.0, 21.0, 14.0, 10.0, listOf("전원", "감압"), MODULE, notes = "출력 전압은 가변저항으로 조절. 5V 기준. $NOTE_TYPICAL", electrical = module(pin("IN+", "IN+", 1.5, 2.5, PinRole.PowerIn(4.5, 40.0)), pin("IN-", "IN−", 1.5, 18.5, PinRole.Ground), pin("OUT+", "OUT+", 41.5, 2.5, PinRole.PowerOut(5.0)), pin("OUT-", "OUT−", 41.5, 18.5, PinRole.Ground))),

        // 입출력
        item("tact-6x6", "택트 스위치 6×6", 6.0, 6.0, 5.0, 0.3, listOf("입력", "스위치"), IO, electrical = tact(6.0, 0.75, 5.25)),
        item("tact-12x12", "택트 스위치 12×12", 12.0, 12.0, 7.3, 1.0, listOf("입력", "스위치"), IO, electrical = tact(12.0, 3.5, 8.5)),
        item("slide-ss12d00", "슬라이드 스위치 SS12D00", 8.6, 3.6, 3.5, 0.5, listOf("입력", "스위치"), IO, notes = "몸체 기준, 레버 제외. $NOTE_TYPICAL", electrical = slideSwitch),
        item("oled-096", "OLED 0.96\" (I2C)", 27.3, 27.8, 3.7, 3.0, listOf("출력", "디스플레이"), IO, electrical = module(*hRow("", listOf("GND", "VCC", "SCL", "SDA"), centered(27.3, 4), 1.27) { n -> when (n) { "GND" -> PinRole.Ground; "VCC" -> PinRole.PowerIn(3.0, 5.5); else -> PinRole.SignalIn(5.5) } }.map { it.copy(id = it.name) }.toTypedArray())),
        item("buzzer-12", "능동 부저 12mm", 12.0, 12.0, 9.5, 2.0, listOf("출력", "소리"), IO, notes = "원통. $NOTE_TYPICAL", electrical = twoTerminal(6.0 - 3.8, 6.0, 6.0 + 3.8, 6.0, PinRole.PowerIn(3.0, 5.5))),
        item("servo-sg90", "마이크로 서보 SG90", 32.2, 12.2, 22.7, 9.0, listOf("출력", "모터"), IO, notes = "고정 날개 포함 외곽, 혼 제외. $NOTE_TYPICAL", electrical = module(pin("GND", "GND", 0.0, 6.1 - PITCH, PinRole.Ground), pin("VCC", "VCC", 0.0, 6.1, PinRole.PowerIn(4.8, 6.0)), pin("SIG", "SIG", 0.0, 6.1 + PITCH, PinRole.SignalIn(5.5, 0.6)))),
        item("usbc-breakout", "USB-C 브레이크아웃", 14.0, 10.0, 3.5, 0.6, listOf("전원", "커넥터"), IO, electrical = module(pin("VBUS", "VBUS", 12.0, 5.0 - PITCH / 2, PinRole.PowerOut(5.0)), pin("GND", "GND", 12.0, 5.0 + PITCH / 2, PinRole.Ground))),

        // 배터리 홀더 추가분
        item("holder-18650-2", "18650 홀더 2구", 77.0, 41.0, 20.0, 13.0, listOf("배터리", "홀더"), POWER, notes = "직렬(7.4V) 기준. 병렬 홀더면 인스펙터에서 고칠 것. $NOTE_TYPICAL", electrical = leads(77.0, 41.0, 7.4)),
        item("holder-aa-3", "AA 홀더 3구", 58.0, 47.0, 15.0, 12.0, listOf("배터리", "홀더"), POWER, electrical = leads(58.0, 47.0, 4.5)),
        item("holder-aa-4", "AA 홀더 4구", 62.0, 58.0, 15.0, 15.0, listOf("배터리", "홀더"), POWER, notes = "4개 나란히 놓는 평판형. $NOTE_TYPICAL", electrical = leads(62.0, 58.0, 6.0)),
        item("holder-aaa-3", "AAA 홀더 3구", 50.0, 36.0, 12.0, 8.0, listOf("배터리", "홀더"), POWER, electrical = leads(50.0, 36.0, 4.5)),
        item("holder-cr2032", "CR2032 홀더", 25.0, 21.0, 5.5, 1.0, listOf("배터리", "홀더", "코인셀"), POWER, electrical = leads(25.0, 21.0, 3.0)),

        // 입력 모듈
        item("joystick-ky023", "조이스틱 모듈 (KY-023)", 34.0, 26.0, 32.0, 10.0, listOf("입력", "조이스틱"), IO, notes = "높이는 스틱 포함. $NOTE_TYPICAL", electrical = joystick),

        // 수동 소자·LED
        resistor,
        led("led-5mm", "LED 5mm", 5.8, 8.6, 0.3),
        led("led-3mm", "LED 3mm", 3.9, 5.3, 0.2),

        // 기구
        plank,

        // 기타
        item("id-card", "신용카드 (보정 확인용)", 85.6, 53.98, 0.76, 5.0, listOf("기타", "보정"), PROTO, notes = "ISO/IEC 7810 ID-1 규격 치수"),
    )
}
