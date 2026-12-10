package com.hayoung.coffeebench.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LayoutGroupTest {
    private fun spec(n: String) = PartSpec(n, Size3.mm(10.0, 10.0, 1.0))

    /** 부품 4개(1..4)를 가로로 늘어놓은 배치. */
    private fun four(): Layout {
        var l = Layout()
        for (i in 0 until 4) l = l.add(spec("p$i"), Point.mm(i * 20.0, 0.0)).first
        return l
    }

    private val p1 = PartId(1)
    private val p2 = PartId(2)
    private val p3 = PartId(3)
    private val p4 = PartId(4)

    @Test
    fun clickingGroupedPartSelectsWholeOuterGroup() {
        val (l1, inner) = four().groupParts(setOf(p1, p2), "안")!!
        val (l2, outer) = l1.groupParts(setOf(p1, p2, p3), "밖")!!
        assertEquals(outer, l2.group(inner)!!.parent)
        assertEquals(setOf(p1, p2, p3), l2.selectionFor(l2.part(p1)!!))
        assertEquals(setOf(p4), l2.selectionFor(l2.part(p4)!!))
    }

    @Test
    fun groupingPartOfAGroupKeepsItInsideThatGroup() {
        val (l1, g) = four().groupParts(setOf(p1, p2, p3), "큰")!!
        val (l2, sub) = l1.groupParts(setOf(p1, p2), "작은")!!
        assertEquals(g, l2.group(sub)!!.parent)
        assertEquals(sub, l2.part(p1)!!.group)
        assertEquals(g, l2.part(p3)!!.group)
    }

    @Test
    fun groupingAnAlreadyGroupedSelectionAgainDoesNothing() {
        val (l1, g) = four().groupParts(setOf(p1, p2), "g")!!
        assertNull(l1.groupParts(setOf(p1, p2), "g2"))
        // 묶음 안에 묶음이 하나만 있는 경우도 다시 감싸지 않는다.
        val (l2, outer) = l1.groupParts(setOf(p1, p2, p3), "밖")!!
        val l3 = l2.ungroup(outer)
        assertEquals(1, l3.groups.size)
        assertNull(l3.groupParts(setOf(p1, p2), "다시"))
        assertEquals(g, l3.part(p1)!!.group)
    }

    @Test
    fun ungroupMovesChildrenUp() {
        val (l1, inner) = four().groupParts(setOf(p1, p2), "안")!!
        val (l2, outer) = l1.groupParts(setOf(p1, p2, p3), "밖")!!
        val l3 = l2.ungroup(outer)
        assertNull(l3.group(outer))
        assertNull(l3.group(inner)!!.parent)
        assertNull(l3.part(p3)!!.group)
    }

    @Test
    fun removingAllPartsDropsEmptyGroups() {
        val (l1, g) = four().groupParts(setOf(p1, p2), "g")!!
        assertNull(l1.remove(setOf(p1, p2)).group(g))
    }

    @Test
    fun duplicatingWholeGroupCopiesGroup() {
        val (l1, g) = four().groupParts(setOf(p1, p2), "g")!!
        val (l2, copies) = l1.duplicate(setOf(p1, p2), Point.mm(0.0, 50.0))
        assertEquals(2, copies.size)
        val copyGroups = l2.parts(copies).map { it.group }.toSet()
        assertEquals(1, copyGroups.size)
        assertTrue(copyGroups.single() != g)
        assertEquals("g", l2.group(copyGroups.single()!!)!!.name)
    }

    @Test
    fun duplicatingPartOfGroupStaysInSameGroup() {
        val (l1, g) = four().groupParts(setOf(p1, p2), "g")!!
        val (l2, copies) = l1.duplicate(setOf(p1), Point.mm(0.0, 50.0))
        assertEquals(g, l2.part(copies.single())!!.group)
    }

    @Test
    fun hiddenSetHidesMembersButOverlapStillCounts() {
        var (l, s) = four().addSet("전원")
        l = l.setMembership(setOf(p1), s, true)
        l = l.update(p2) { it.copy(center = Point.mm(5.0, 0.0)) }
        l = l.updateSet(s) { it.copy(hidden = true) }
        assertFalse(l.isVisible(l.part(p1)!!))
        assertTrue(l.isVisible(l.part(p2)!!))
        assertEquals(setOf(p1, p2), l.overlappingIds())
        assertEquals(p2, l.topmostAt(Vec2(2.0, 0.0))?.id)
    }

    @Test
    fun removingSetClearsMembership() {
        var (l, s) = four().addSet("x")
        l = l.setMembership(setOf(p1, p2), s, true).removeSet(s)
        assertTrue(l.parts.all { it.sets.isEmpty() })
    }

    @Test
    fun rotateGroupAroundPivot() {
        val l = four().rotate(setOf(p1, p2), Vec2(10.0, 0.0), Angle.deg(180))
        assertEquals(Point.mm(20.0, 0.0), l.part(p1)!!.center)
        assertEquals(Point.mm(0.0, 0.0), l.part(p2)!!.center)
        assertEquals(Angle.deg(180), l.part(p1)!!.rotation)
    }
}

class PartTopLeftTest {
    @Test
    fun topLeftFollowsRotation() {
        val p = Part(PartId(1), PartSpec("a", Size3.mm(20.0, 10.0, 1.0)), Point.mm(0.0, 0.0), Angle.deg(90))
        // 90° 시계 방향: 원래 왼쪽 위(-10,-5)가 (5,-10)으로 간다.
        assertEquals(Point.mm(5.0, -10.0), p.topLeft())
        assertEquals(Point.mm(0.0, 0.0), p.withTopLeft(Point.mm(5.0, -10.0)).center)
    }

    @Test
    fun resizeKeepsTopLeft() {
        val p = Part(PartId(1), PartSpec("a", Size3.mm(20.0, 10.0, 1.0)), Point.mm(0.0, 0.0))
        val r = p.withSize(Size3.mm(40.0, 10.0, 1.0))
        assertEquals(p.topLeft(), r.topLeft())
        assertEquals(Point.mm(10.0, 0.0), r.center)
    }
}

class LibraryTest {
    private val lib = Library(
        listOf(
            LibraryItem("a", PartSpec("Arduino Nano", Size3.mm(45.0, 18.0, 8.0), tags = listOf("보드"), weight = Weight.g(7.0)), true, lastUsed = 5),
            LibraryItem("b", PartSpec("18650", Size3.mm(65.0, 18.4, 18.4), tags = listOf("배터리"), weight = Weight.g(46.0)), true),
            LibraryItem("c", PartSpec("버튼", Size3.mm(6.0, 6.0, 5.0), tags = listOf("입력"), notes = "택트 스위치"), false, lastUsed = 9),
        ),
    )

    @Test
    fun searchMatchesNameTagsAndNotes() {
        assertEquals(listOf("a"), lib.search("nano", emptySet(), LibrarySort.Name).map { it.id })
        assertEquals(listOf("b"), lib.search("배터", emptySet(), LibrarySort.Name).map { it.id })
        assertEquals(listOf("c"), lib.search("택트", emptySet(), LibrarySort.Name).map { it.id })
        assertEquals(listOf("a"), lib.search("", setOf("보드"), LibrarySort.Name).map { it.id })
    }

    @Test
    fun sorts() {
        assertEquals(listOf("c", "a", "b"), lib.search("", emptySet(), LibrarySort.Area).map { it.id })
        assertEquals(listOf("c", "a", "b"), lib.search("", emptySet(), LibrarySort.Recent).map { it.id })
        assertEquals(listOf("a", "b", "c"), lib.search("", emptySet(), LibrarySort.Weight).map { it.id })
    }

    @Test
    fun ledStripLengthFromCount() {
        val item = DefaultLibrary.items.first { it.id == "builtin:ws2812b-strip-60" }
        val s = item.instantiate(ParamValues(mapOf("count" to "30")))
        assertEquals(Length.mm(500.1), s.size.w)
        assertEquals(Weight.g(10.5), s.weight)
        assertEquals("30", s.props["param.count"])
    }

    @Test
    fun defaultLibraryIsConsistent() {
        val items = DefaultLibrary.items
        assertEquals(items.size, items.map { it.id }.toSet().size, "기본 부품 id가 겹침")
        assertTrue(items.all { it.builtIn && it.id.startsWith("builtin:") })
        assertTrue(items.all { it.spec.size.w.centiMm > 0 && it.spec.size.h.centiMm > 0 && it.spec.size.d.centiMm > 0 })
    }

    @Test
    fun builtInItemsCannotBeRemoved() {
        assertEquals(3, lib.remove("a").items.size)
        assertEquals(2, lib.remove("c").items.size)
    }
}

class MarqueeTouchTest {
    private fun layoutWith(vararg parts: Triple<Point, Size3, Angle>): Layout {
        var l = Layout()
        parts.forEachIndexed { i, (c, s, a) -> l = l.add(PartSpec("p$i", s), c, a).first }
        return l
    }

    @Test
    fun rotatedPartTouchedOnlyByMarqueeCornerIsSelected() {
        // 45° 돌린 10x10 정사각형: 오른쪽 꼭짓점이 (7.07, 0)
        val l = layoutWith(Triple(Point.mm(0.0, 0.0), Size3.mm(10.0, 10.0, 1.0), Angle.deg(45)))
        assertEquals(listOf(PartId(1)), l.visibleTouching(Bounds(7.0, -1.0, 20.0, 1.0)).map { it.id })
    }

    @Test
    fun partOutsideIsNotSelected() {
        val l = layoutWith(Triple(Point.mm(0.0, 0.0), Size3.mm(10.0, 10.0, 1.0), Angle.ZERO))
        assertTrue(l.visibleTouching(Bounds(5.01, 5.01, 20.0, 20.0)).isEmpty())
        // 변에 맞닿기만 해도 닿은 것으로 본다.
        assertEquals(1, l.visibleTouching(Bounds(5.0, -1.0, 20.0, 1.0)).size)
    }

    @Test
    fun boundingBoxOverlapButShapeMissIsNotSelected() {
        // 45° 정사각형의 경계 상자(±7.07) 모서리 근처는 실제로 비어 있다.
        val l = layoutWith(Triple(Point.mm(0.0, 0.0), Size3.mm(10.0, 10.0, 1.0), Angle.deg(45)))
        assertTrue(l.visibleTouching(Bounds(5.5, 5.5, 7.0, 7.0)).isEmpty())
    }

    @Test
    fun hiddenPartsAreNotTouched() {
        val l = layoutWith(Triple(Point.mm(0.0, 0.0), Size3.mm(10.0, 10.0, 1.0), Angle.ZERO))
            .update(PartId(1)) { it.copy(hidden = true) }
        assertTrue(l.visibleTouching(Bounds(-1.0, -1.0, 1.0, 1.0)).isEmpty())
    }
}
