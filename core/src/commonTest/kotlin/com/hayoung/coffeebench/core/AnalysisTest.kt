package com.hayoung.coffeebench.core

import com.hayoung.coffeebench.core.io.ProjectXml
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** 테스트용 부품 정의. 기본 라이브러리에 기대지 않는다. */
private object T {
    fun pin(id: String, x: Double, y: Double, role: PinRole) = PinDef(id, id, Length.mm(x), Length.mm(y), role)

    fun battery(volts: Double) = PartSpec(
        "배터리", Size3.mm(20.0, 10.0, 5.0),
        electrical = Electrical(listOf(pin("+", 0.0, 5.0, PinRole.PowerOut(volts)), pin("-", 20.0, 5.0, PinRole.Ground))),
    )

    fun led(vf: Double = 2.0) = PartSpec(
        "LED", Size3.mm(5.0, 5.0, 8.0), props = mapOf(Props.LED_VF to fmtNumber(vf)),
        electrical = Electrical(listOf(pin("a", 0.0, 2.5, PinRole.LedAnode), pin("k", 5.0, 2.5, PinRole.LedCathode))),
    )

    fun resistor(ohm: Double) = PartSpec(
        "저항", Size3.mm(6.0, 2.0, 2.0), props = mapOf(Props.RESISTANCE to fmtNumber(ohm)),
        electrical = Electrical(listOf(pin("1", 0.0, 1.0, PinRole.Passive), pin("2", 6.0, 1.0, PinRole.Passive))),
    )

    fun mcu() = PartSpec(
        "MCU", Size3.mm(20.0, 10.0, 3.0),
        electrical = Electrical(
            listOf(
                pin("3V3", 0.0, 0.0, PinRole.PowerOut(3.3)),
                pin("GND", 5.0, 0.0, PinRole.Ground),
                pin("IO1", 10.0, 0.0, PinRole.Gpio(3.6, 3.3)),
                pin("IO2", 15.0, 0.0, PinRole.Gpio(3.6, 3.3)),
                pin("5V", 20.0, 0.0, PinRole.PowerIn(4.4, 6.0)),
            ),
        ),
    )

    fun ws2812() = PartSpec(
        "WS2812B", Size3.mm(5.0, 5.0, 1.6),
        electrical = Electrical(
            listOf(pin("VDD", 0.0, 0.0, PinRole.PowerIn(3.5, 5.3)), pin("DIN", 5.0, 0.0, PinRole.SignalIn(5.3)), pin("GND", 0.0, 5.0, PinRole.Ground)),
        ),
    )

    fun switch() = PartSpec(
        "스위치", Size3.mm(8.0, 4.0, 4.0),
        electrical = Electrical(
            pins = listOf(pin("1", 0.0, 2.0, PinRole.Passive), pin("C", 4.0, 2.0, PinRole.Passive), pin("3", 8.0, 2.0, PinRole.Passive)),
            bridges = listOf(Bridge(listOf("C", "1"), "a"), Bridge(listOf("C", "3"), "b")),
            states = PartStates("위치", listOf(ParamDef.Choice("a", "A"), ParamDef.Choice("b", "B"))),
        ),
    )

    /** 2줄 × 3칸 미니 브레드보드: 각 세로 칸(위·아래 2구멍)이 이어짐. 구멍은 (2.54*i, 0) / (2.54*i, 2.54). */
    fun breadboard() = PartSpec(
        "브레드보드", Size3.mm(2.54 * 2, 2.54, 8.0),
        electrical = Electrical(
            pins = (0..2).flatMap { i -> listOf(pin("t$i", 2.54 * i, 0.0, PinRole.Passive), pin("b$i", 2.54 * i, 2.54, PinRole.Passive)) },
            bridges = (0..2).map { i -> Bridge(listOf("t$i", "b$i")) },
            acceptsInserts = true,
        ),
    )
}

class AnalysisTest {
    private fun place(l: Layout, spec: PartSpec, x: Double = 0.0, y: Double = 0.0): Pair<Layout, PartId> {
        val (l2, id) = l.add(spec, Point.mm(0.0, 0.0))
        return l2.update(id) { it.withTopLeft(Point.mm(x, y)) } to id
    }

    private fun connect(l: Layout, a: PartId, ap: String, b: PartId, bp: String, medium: Medium = Medium.Dupont(200, "mm")) =
        l.connect(PinRef(a, ap), PinRef(b, bp), medium)!!.first

    /** 전선 충돌은 시험 배치의 직선 경로 때문에 생기므로, 그 검사를 보는 테스트 밖에서는 뺀다. */
    private fun kinds(l: Layout) = Analysis(l).issues.filter { it.kind != "전선 충돌" }.map { it.severity to it.kind }

    @Test
    fun deliberateShortIsCaught() {
        var (l, bat) = place(Layout(), T.battery(4.5))
        l = connect(l, bat, "+", bat, "-")
        val a = Analysis(l)
        assertEquals(1, a.errorCount)
        assertTrue(a.issues.single { it.severity == Severity.Error }.message.contains("GND"))
    }

    @Test
    fun differentSuppliesTiedTogether() {
        var (l, bat) = place(Layout(), T.battery(4.5))
        val (l2, mcu) = place(l, T.mcu(), 50.0, 0.0)
        l = connect(l2, bat, "+", mcu, "3V3")
        assertTrue(Severity.Error to "단락" in kinds(l))
    }

    @Test
    fun gpioToGpioAndGpioToGroundAreWarnings() {
        var (l, mcu) = place(Layout(), T.mcu())
        l = connect(l, mcu, "IO1", mcu, "IO2")
        assertTrue(Severity.Warning to "출력 직결" in kinds(l))
        val (l2, m2) = place(Layout(), T.mcu())
        assertTrue(Severity.Warning to "출력 직결" in kinds(connect(l2, m2, "IO1", m2, "GND")))
    }

    @Test
    fun breadboardInsertsJoinNets() {
        var (l, bb) = place(Layout(), T.breadboard(), 100.0, 100.0)
        // 배터리 + 핀을 구멍 t0 위에, 다른 부품 없이 - 핀은 멀리 → 그다음 - 를 b0과 같은 칸으로 잇는 전선
        val (l2, bat) = place(l, T.battery(3.0), 100.0, 95.0) // + 핀 = (100, 100) = t0
        l = l2
        val a = Analysis(l)
        assertEquals(PinRef(bb, "t0"), a.inserts[PinRef(bat, "+")])
        l = connect(l, bat, "-", bb, "b0", Medium.SolidJumper)
        assertTrue(Severity.Error to "단락" in kinds(l), "브레드보드 같은 칸을 통한 단락")
    }

    @Test
    fun ledCurrentChecks() {
        fun circuit(ohm: Double?): Layout {
            var (l, bat) = place(Layout(), T.battery(3.0))
            val (l2, led) = place(l, T.led(2.0), 30.0, 0.0)
            l = connect(l2, bat, "+", led, "a")
            if (ohm == null) return connect(l, led, "k", bat, "-")
            val (l3, r) = place(l, T.resistor(ohm), 60.0, 0.0)
            l = connect(l3, led, "k", r, "1")
            return connect(l, r, "2", bat, "-")
        }
        assertEquals(emptyList(), kinds(circuit(100.0)), "10mA는 정상")
        assertTrue(Severity.Error to "LED 저항" in kinds(circuit(22.0)), "45mA는 과전류")
        assertTrue(Severity.Warning to "LED 저항" in kinds(circuit(10_000.0)), "0.1mA는 어두움")
        assertTrue(Severity.Error to "LED 저항" in kinds(circuit(null)), "저항 없음")
    }

    @Test
    fun ledResistorOnAnodeSideAndGpioDrive() {
        var (l, mcu) = place(Layout(), T.mcu())
        val (l2, r) = place(l, T.resistor(330.0), 0.0, 30.0)
        val (l3, led) = place(l2, T.led(2.0), 30.0, 30.0)
        l = connect(l3, mcu, "IO1", r, "1")
        l = connect(l, r, "2", led, "a")
        l = connect(l, led, "k", mcu, "GND")
        assertEquals(emptyList(), kinds(l), "(3.3-2.0)/330 ≈ 3.9mA")
    }

    @Test
    fun reversedLed() {
        var (l, bat) = place(Layout(), T.battery(3.0))
        val (l2, led) = place(l, T.led(), 30.0, 0.0)
        val (l3, r) = place(l2, T.resistor(100.0), 60.0, 0.0)
        l = connect(l3, bat, "+", r, "1")
        l = connect(l, r, "2", led, "k")
        l = connect(l, led, "a", bat, "-")
        assertTrue(Severity.Warning to "LED 극성" in kinds(l))
    }

    @Test
    fun voltageChecks() {
        // 5V 배터리를 GPIO에 → 오류
        var (l, bat) = place(Layout(), T.battery(5.0))
        val (l2, mcu) = place(l, T.mcu(), 50.0, 0.0)
        assertTrue(Severity.Error to "전압 초과" in kinds(connect(l2, bat, "+", mcu, "IO1")))
        // 3V 배터리를 5V 입력에 → 범위 미달 경고
        val (l3, b3) = place(Layout(), T.battery(3.0))
        val (l4, m4) = place(l3, T.mcu(), 50.0, 0.0)
        assertTrue(Severity.Warning to "전원 범위" in kinds(connect(l4, b3, "+", m4, "5V")))
    }

    @Test
    fun ws2812SignalLevel() {
        var (l, bat) = place(Layout(), T.battery(5.0))
        val (l2, mcu) = place(l, T.mcu(), 50.0, 0.0)
        val (l3, px) = place(l2, T.ws2812(), 100.0, 0.0)
        l = connect(l3, bat, "+", px, "VDD")
        l = connect(l, bat, "-", px, "GND")
        l = connect(l, mcu, "IO1", px, "DIN")
        assertTrue(Severity.Warning to "신호 레벨" in kinds(l), "3.3V < 0.7 × 5V")
    }

    @Test
    fun switchStateChangesNets() {
        var (l, bat) = place(Layout(), T.battery(3.0))
        val (l2, sw) = place(l, T.switch(), 50.0, 0.0)
        l = connect(l2, bat, "+", sw, "C")
        l = connect(l, sw, "3", bat, "-")
        assertTrue(kinds(l).isEmpty(), "A 위치에서는 C-1만 이어짐")
        l = l.update(sw) { it.copy(spec = it.spec.copy(props = it.spec.props + (Props.STATE to "b"))) }
        assertTrue(Severity.Error to "단락" in kinds(l), "B 위치에서 단락")
    }

    @Test
    fun wireCollisions() {
        var (l, bat) = place(Layout(), T.battery(3.0), 0.0, 0.0)
        val (l2, mcu) = place(l, T.mcu(), 100.0, 0.0)
        val (l3, block) = place(l2, PartSpec("가림판", Size3.mm(10.0, 30.0, 1.0)), 50.0, -10.0)
        l = connect(l3, bat, "+", mcu, "5V")
        val issues = Analysis(l).issues
        assertTrue(issues.any { it.kind == "전선 충돌" && block in it.parts }, "전선이 부품 몸체를 지남")
        assertTrue(issues.any { it.kind == "전선 충돌" && it.pins.isNotEmpty() }, "전선이 MCU의 다른 핀 위를 지남")
    }

    @Test
    fun exposedSolderTouchingOtherNet() {
        // MCU의 3V3 핀에 전선을 납땜. 바로 옆 GND 핀이 0.8mm 거리 → 노출 접촉
        val tight = T.mcu().copy(
            electrical = Electrical(
                listOf(
                    T.pin("3V3", 0.0, 0.0, PinRole.PowerOut(3.3)),
                    T.pin("GND", 0.8, 0.0, PinRole.Ground),
                ),
            ),
        )
        var (l, m) = place(Layout(), tight)
        val (l2, bat) = place(l, T.battery(3.3), 0.0, 40.0)
        l = l2.connect(PinRef(m, "3V3"), PinRef(bat, "+"), Medium.Wire(26), Joint.Solder)!!.first
        assertTrue(Severity.Error to "노출 접촉" in kinds(l))
        val shrunk = l.updateConnection(l.connections.single().id) { it.copy(joint = Joint.SolderHeatShrink(1.5, 10.0)) }
        assertTrue(Severity.Error to "노출 접촉" !in kinds(shrunk), "열수축이면 노출 없음")
    }

    @Test
    fun netNamesAutoAndCustom() {
        var (l, mcu) = place(Layout(), T.mcu())
        val (l2, led) = place(l, T.led(), 0.0, 30.0)
        l = connect(l2, mcu, "IO1", led, "a")
        val a = Analysis(l)
        assertEquals("MCU·3V3", a.netOf(PinRef(mcu, "3V3"))!!.name)
        assertEquals("GND", a.netOf(PinRef(mcu, "GND"))!!.name)
        val sig = a.netOf(PinRef(led, "a"))!!
        assertTrue(sig.name.startsWith("NET "))
        val renamed = Analysis(l.renameNet(sig.key, "LED_DRV"))
        assertEquals("LED_DRV", renamed.netOf(PinRef(led, "a"))!!.name)
    }

    @Test
    fun removingPartDropsItsConnectionsAndDuplicateCopiesInternalOnes() {
        var (l, bat) = place(Layout(), T.battery(3.0))
        val (l2, led) = place(l, T.led(), 30.0, 0.0)
        l = connect(l2, bat, "+", led, "a")
        assertTrue(l.remove(setOf(led)).connections.isEmpty())
        val (dup, _) = l.duplicate(setOf(bat, led), Point.mm(0.0, 50.0))
        assertEquals(2, dup.connections.size)
    }

    @Test
    fun connectionsAndElectricalSurviveXml() {
        var (l, bat) = place(Layout(), T.battery(3.0))
        val (l2, sw) = place(l, T.switch(), 50.0, 0.0)
        l = l2.connect(PinRef(bat, "+"), PinRef(sw, "C"), Medium.Wire(24), Joint.SolderHeatShrink(2.0, 8.0), listOf(Point.mm(25.0, 20.0)))!!.first
        l = connect(l, sw, "1", bat, "-", Medium.Dupont(100, "mf"))
        l = l.renameNet(PinRef(bat, "+"), "BAT")
        val back = ProjectXml.decode(ProjectXml.encode(l))
        assertEquals(l, back)
        assertNotNull(back.part(sw)!!.spec.electrical.states)
    }
}
