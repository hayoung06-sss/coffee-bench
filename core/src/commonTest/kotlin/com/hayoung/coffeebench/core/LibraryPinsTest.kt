package com.hayoung.coffeebench.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryPinsTest {
    private fun item(id: String) = DefaultLibrary.items.first { it.id == "builtin:$id" }

    /** 기본 정의와, 규격 부품이면 기본 규격으로 만든 정의. */
    private fun specs(): List<Pair<String, PartSpec>> = DefaultLibrary.items.flatMap { i ->
        listOf(i.id to i.spec) + listOfNotNull(i.parametric?.let { i.id + " (기본 규격)" to i.instantiate(ParamValues.defaults(it.params)) })
    }

    @Test
    fun pinsLieInsideTheirPartBox() {
        for ((id, s) in specs()) for (p in s.electrical.pins) {
            assertTrue(p.x.centiMm in 0..s.size.w.centiMm && p.y.centiMm in 0..s.size.h.centiMm, "$id 핀 ${p.id} (${p.x}, ${p.y})가 상자 밖")
        }
    }

    @Test
    fun pinIdsUniqueAndBridgesValid() {
        for ((id, s) in specs()) {
            val e = s.electrical
            val ids = e.pins.map { it.id }
            assertEquals(ids.size, ids.toSet().size, "$id 핀 id 중복")
            for (b in e.bridges) {
                assertTrue(b.pins.all { it in ids }, "$id 내부 연결에 없는 핀: ${b.pins}")
                b.whenState?.let { st -> assertTrue(e.states?.options?.any { it.id == st } == true, "$id 상태 $st 가 정의되지 않음") }
            }
        }
    }

    @Test
    fun projectPartsHavePins() {
        for (id in listOf(
            "esp32-devkitc", "esp32-c3-supermini", "breadboard-170", "slide-ss12d00", "resistor-quarter", "led-5mm", "led-3mm",
            "ws2812b-5050", "ws2812b-strip-60", "joystick-ky023", "holder-aa-3", "holder-18650-1",
        )) assertTrue(item(id).spec.electrical.pins.isNotEmpty(), "$id 핀 없음")
        assertEquals(38, item("esp32-devkitc").spec.electrical.pins.size)
        assertEquals(16, item("esp32-c3-supermini").spec.electrical.pins.size)
        assertEquals(40, item("rpi-pico").spec.electrical.pins.size)
        assertEquals(40, item("rpi-zero-2w").spec.electrical.pins.size)
    }

    @Test
    fun esp32Roles() {
        val pins = item("esp32-devkitc").spec.electrical.pins
        assertEquals(PinRole.PowerOut(3.3), pins.first { it.name == "3V3" }.role)
        assertEquals(PinRole.PowerIn(4.4, 6.0), pins.first { it.name == "5V" }.role)
        assertEquals(3, pins.count { it.role == PinRole.Ground })
        assertEquals(PinRole.Gpio(3.6, 3.3), pins.first { it.name == "IO2" }.role)
        assertEquals(PinRole.Passive, pins.first { it.name == "CLK" }.role)
    }

    @Test
    fun breadboard170Grid() {
        val e = item("breadboard-170").spec.electrical
        assertTrue(e.acceptsInserts)
        assertEquals(170, e.pins.size)
        assertEquals(34, e.bridges.size)
        assertTrue(e.bridges.all { it.pins.size == 5 })
        // 같은 열의 a와 e는 2.54×4, e와 f는 7.62 간격
        val a1 = e.pin("a1")!!; val e1 = e.pin("e1")!!; val f1 = e.pin("f1")!!; val a2 = e.pin("a2")!!
        assertEquals(1016L, e1.y.centiMm - a1.y.centiMm)
        assertEquals(762L, f1.y.centiMm - e1.y.centiMm)
        assertEquals(254L, a2.x.centiMm - a1.x.centiMm)
    }

    @Test
    fun breadboardsWithRails() {
        val e400 = item("breadboard-400").spec.electrical
        assertEquals(400, e400.pins.size)
        assertEquals(60 + 4, e400.bridges.size)
        val e830 = item("breadboard-830").spec.electrical
        assertEquals(830, e830.pins.size)
        assertEquals(126 + 4, e830.bridges.size)
        assertTrue(e830.bridges.filter { it.pins.first().startsWith("rail") }.all { it.pins.size == 50 })
    }

    @Test
    fun ledKeepsPinsAfterInstantiate() {
        val s = item("led-5mm").instantiate(ParamValues(mapOf("color" to "blue")))
        assertEquals(listOf(PinRole.LedAnode, PinRole.LedCathode), s.electrical.pins.map { it.role })
        assertEquals(254L, s.electrical.pins[1].x.centiMm - s.electrical.pins[0].x.centiMm)
    }

    @Test
    fun stripEndPadsFollowLength() {
        val s = item("ws2812b-strip-60").instantiate(ParamValues(mapOf("count" to "10")))
        val end = s.electrical.pins.filter { it.id.startsWith("E-") }
        assertEquals(3, end.size)
        assertTrue(end.all { it.x == s.size.w })
        assertTrue(s.electrical.bridges.any { it.pins.toSet() == setOf("S-5V", "E-5V") })
    }

    @Test
    fun switchStates() {
        val e = item("slide-ss12d00").spec.electrical
        assertEquals(listOf(Bridge(listOf("COM", "1"), "a")), e.activeBridges(null))
        assertEquals(listOf(Bridge(listOf("COM", "3"), "b")), e.activeBridges("b"))
        val tact = item("tact-6x6").spec.electrical
        assertEquals(2, tact.activeBridges(null).size)
        assertEquals(3, tact.activeBridges("pressed").size)
    }

    @Test
    fun batteryVoltages() {
        fun plus(id: String) = (item(id).spec.electrical.pin("+")!!.role as PinRole.PowerOut).volts
        assertEquals(4.5, plus("holder-aa-3"))
        assertEquals(3.7, plus("holder-18650-1"))
        assertEquals(3.0, plus("holder-cr2032"))
    }

    @Test
    fun boxedJumpersAndWiresRemoved() {
        for (id in listOf("jumper-dupont", "jumper-solid", "wire-awg")) assertNull(DefaultLibrary.items.firstOrNull { it.id == "builtin:$id" })
    }
}
