package com.hayoung.coffeebench.core

import com.hayoung.coffeebench.core.io.ProjectFormatException
import com.hayoung.coffeebench.core.io.ProjectXml
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ProjectXmlTest {
    private fun sample(): Layout {
        var l = Layout()
        l = l.add(
            PartSpec(
                "Arduino Nano <클론> & \"따옴표\"",
                Size3.mm(45.0, 18.0, 8.0),
                tags = listOf("보드", "ATmega328P"),
                color = Rgb(0x1E88E5),
                weight = Weight.g(7.05),
                manufacturer = "Arduino",
                url = "https://example.com/nano?a=1&b=2",
                notes = "여러 줄\n메모",
            ),
            Point.mm(12.34, -5.6),
            Angle.deg(12.5),
        ).first
        l = l.add(PartSpec("18650", Size3.mm(65.0, 18.4, 18.4)), Point.mm(100.0, 0.0)).first
        l = l.add(PartSpec("버튼", Size3.mm(6.0, 6.0, 5.0)), Point.mm(0.0, 40.0)).first
        l = l.groupParts(setOf(PartId(1), PartId(2)), "본체")!!.first
        val (l2, s) = l.addSet("전원")
        l = l2.setMembership(setOf(PartId(2), PartId(3)), s, true)
            .updateSet(s) { it.copy(hidden = true) }
            .update(PartId(3)) { it.copy(hidden = true) }
        return l
    }

    @Test
    fun roundTripKeepsEverything() {
        val original = sample()
        val text = ProjectXml.encode(original)
        assertEquals(original, ProjectXml.decode(text))
    }

    @Test
    fun valuesAreHumanReadableMillimetres() {
        val text = ProjectXml.encode(sample())
        assertTrue("w=\"45.00\"" in text, text)
        assertTrue("cx=\"12.34\"" in text, text)
        assertTrue("cy=\"-5.60\"" in text, text)
        assertTrue("rotation=\"12.50\"" in text, text)
        assertTrue("weight=\"7.05\"" in text, text)
        assertTrue("<tag>보드</tag>" in text, text)
        assertTrue(text.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"") || text.startsWith("<?xml version='1.0' encoding='UTF-8'"), text.take(80))
        assertTrue("\n  <part" in text, "2칸 들여쓰기: " + text.take(200))
    }

    @Test
    fun handEditedValuesAreRounded() {
        val text = """
            <coffeebench version="1">
              <part id="7" cx="1.234" cy="2" rotation="-90">
                <spec name="x" w="10" h="5.5" d="1"/>
              </part>
              <futureThing foo="bar"/>
            </coffeebench>
        """.trimIndent()
        val l = ProjectXml.decode(text)
        val p = l.parts.single()
        assertEquals(Point.mm(1.23, 2.0), p.center)
        assertEquals(Angle.deg(270), p.rotation)
        assertEquals(8L, l.nextId)
    }

    @Test
    fun badNumberGivesReadableError() {
        val e = assertFailsWith<ProjectFormatException> {
            ProjectXml.decode("""<coffeebench><part id="1" cx="abc" cy="0"><spec name="x" w="1" h="1" d="1"/></part></coffeebench>""")
        }
        assertTrue("중심 x" in (e.message ?: ""), e.message)
    }

    @Test
    fun libraryRoundTrip() {
        val lib = Library(
            listOf(
                LibraryItem("builtin:nano", PartSpec("Nano", Size3.mm(45.0, 18.0, 8.0)), builtIn = true, lastUsed = 100),
                LibraryItem("user:1", PartSpec("내 기판", Size3.mm(30.0, 20.0, 1.6), tags = listOf("자작")), builtIn = false, lastUsed = 50),
            ),
        )
        val decoded = ProjectXml.decodeLibrary(ProjectXml.encodeLibrary(lib))
        assertEquals(listOf(lib.items[1]), decoded.items)
        assertEquals(mapOf("builtin:nano" to 100L), decoded.builtInLastUsed)
    }
}
