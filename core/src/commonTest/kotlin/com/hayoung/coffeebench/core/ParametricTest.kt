package com.hayoung.coffeebench.core

import com.hayoung.coffeebench.core.io.ProjectXml
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OhmsTest {
    @Test
    fun parsesCommonNotations() {
        assertEquals(220.0, Ohms.parse("220"))
        assertEquals(4700.0, Ohms.parse("4.7k"))
        assertEquals(4700.0, Ohms.parse("4k7"))
        assertEquals(1_000_000.0, Ohms.parse("1M"))
        assertEquals(2200.0, Ohms.parse("2.2 kΩ"))
        assertEquals(4.7, Ohms.parse("4R7"))
        assertNull(Ohms.parse("1m"), "소문자 m은 밀리와 헷갈리므로 거부")
        assertNull(Ohms.parse("4k7k"))
        assertNull(Ohms.parse("abc"))
    }

    @Test
    fun formats() {
        assertEquals("220Ω", Ohms.format(220.0))
        assertEquals("4.7kΩ", Ohms.format(4700.0))
        assertEquals("1MΩ", Ohms.format(1e6))
        assertEquals(61, Ohms.e12.size)
    }
}

class ParametricItemsTest {
    private fun item(id: String) = DefaultLibrary.items.first { it.id == "builtin:$id" }

    @Test
    fun plankWeightFromMaterialDensity() {
        val s = item("plank").instantiate(ParamValues(mapOf("material" to "acrylic", "w" to "100", "h" to "50", "t" to "3")))
        // 100×50×3 mm = 15 cm³ × 1.19 = 17.85 g
        assertEquals(Weight.g(17.85), s.weight)
        assertEquals("acrylic", s.props[Props.MATERIAL])
        assertTrue(s.name.startsWith("아크릴 판"))
    }

    @Test
    fun resizingAPlankRecalculatesWeight() {
        val spec = item("plank").instantiate(ParamValues(mapOf("material" to "plywood", "w" to "100", "h" to "100", "t" to "10")))
        val p = Part(PartId(1), spec, Point.mm(0.0, 0.0))
        assertEquals(Weight.g(60.0), p.spec.weight)
        assertEquals(Weight.g(120.0), p.withSize(spec.size.copy(d = Length.mm(20))).spec.weight)
    }

    @Test
    fun ledColorSetsForwardVoltage() {
        val s = item("led-5mm").instantiate(ParamValues(mapOf("color" to "blue")))
        assertEquals("3", s.props[Props.LED_VF])
        assertEquals("LED 5mm 파랑", s.name)
    }

    @Test
    fun resistorAcceptsKiloNotation() {
        val def = item("resistor-quarter").parametric!!.params.single()
        val v = def.normalize("4k7")!!
        val s = item("resistor-quarter").instantiate(ParamValues(mapOf("ohm" to v)))
        assertEquals("저항 4.7kΩ", s.name)
        assertEquals("4700", s.props[Props.RESISTANCE])
    }

    @Test
    fun jumpersAndWires() {
        val d = item("jumper-dupont").instantiate(ParamValues(mapOf("length" to "300", "ends" to "mf", "color" to "black")))
        assertEquals(Length.mm(300), d.size.w)
        assertEquals("듀폰 점퍼 수-암 30cm 검정", d.name)
        val j = item("jumper-solid").instantiate(ParamValues(mapOf("span" to "10", "color" to "green")))
        assertEquals(Length.mm(25.4), j.size.w)
        val w = item("wire-awg").instantiate(ParamValues(mapOf("awg" to "26", "length" to "250", "color" to "blue")))
        assertEquals(Size3.mm(250.0, 1.2, 1.2), w.size)
        assertEquals("26", w.props[Props.WIRE_AWG])
    }

    @Test
    fun paramValuesRoundTripThroughProps() {
        val it = item("plank")
        val s = it.instantiate(ParamValues(mapOf("material" to "mdf", "w" to "80", "h" to "40", "t" to "6")))
        val back = ParamValues.fromProps(it.parametric!!.params, s.props)
        assertEquals(mapOf("material" to "mdf", "w" to "80", "h" to "40", "t" to "6"), back.raw)
    }

    @Test
    fun everyParametricItemBuildsWithDefaults() {
        for (i in DefaultLibrary.items.filter { it.parametric != null }) {
            val s = i.instantiate(ParamValues.defaults(i.parametric!!.params))
            assertTrue(s.size.w.centiMm > 0 && s.size.h.centiMm > 0 && s.size.d.centiMm > 0, i.id)
            assertEquals(i.id, s.props[Props.TEMPLATE])
        }
    }

    @Test
    fun propsSurviveXml() {
        var l = Layout()
        val spec = item("led-3mm").instantiate(ParamValues(mapOf("color" to "green")))
        l = l.add(spec, Point.mm(1.0, 2.0)).first
        assertEquals(l, ProjectXml.decode(ProjectXml.encode(l)))
    }
}
