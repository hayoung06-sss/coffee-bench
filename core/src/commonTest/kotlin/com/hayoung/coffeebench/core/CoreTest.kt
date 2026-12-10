package com.hayoung.coffeebench.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LengthSnapTest {
    @Test
    fun snapsToNearestMultiple() {
        assertEquals(Length.mm(10), Length.mm(10.4).snap(Length.mm(1)))
        assertEquals(Length.mm(11), Length.mm(10.5).snap(Length.mm(1)))
        assertEquals(Length.mm(-10), Length.mm(-10.4).snap(Length.mm(1)))
        assertEquals(Length.mm(5.08), Length.mm(4.0).snap(Length.mm(2.54)))
    }
}

class AngleTest {
    @Test
    fun normalizesIntoFullTurn() {
        assertEquals(Angle.deg(350), Angle.deg(-10))
        assertEquals(Angle.ZERO, Angle.deg(360))
        assertEquals(Angle.deg(10), Angle.deg(350) + Angle.deg(20))
    }

    @Test
    fun snapsToStep() {
        assertEquals(Angle.deg(15), Angle.deg(14.0).snap(Angle.deg(15)))
        assertEquals(Angle.ZERO, Angle.deg(358.0).snap(Angle.deg(15)))
        assertEquals("12.5°", Angle.deg(12.5).toString())
    }
}

class PartGeometryTest {
    private fun box(id: Long, x: Double, y: Double, w: Double, h: Double, deg: Double = 0.0) =
        Part(PartId(id), PartSpec("p$id", Size3.mm(w, h, 1.0)), Point.mm(x, y), Angle.deg(deg))

    @Test
    fun touchingEdgesDoNotOverlap() {
        assertFalse(box(1, 0.0, 0.0, 10.0, 10.0).overlaps(box(2, 10.0, 0.0, 10.0, 10.0)))
        assertTrue(box(1, 0.0, 0.0, 10.0, 10.0).overlaps(box(2, 9.99, 0.0, 10.0, 10.0)))
    }

    @Test
    fun rotatedOverlapUsesRealShapeNotBoundingBox() {
        // 45° 돌린 10x10 정사각형의 경계 상자는 ±7.07까지지만 실제 모서리 근처는 비어 있다.
        val diamond = box(1, 0.0, 0.0, 10.0, 10.0, 45.0)
        val corner = box(2, 6.5, 6.5, 2.0, 2.0)
        assertTrue(diamond.bounds().intersects(corner.bounds()))
        assertFalse(diamond.overlaps(corner))
    }

    @Test
    fun containsRespectsRotation() {
        val bar = box(1, 0.0, 0.0, 20.0, 2.0, 90.0)
        assertTrue(bar.contains(Vec2(0.0, 9.0)))
        assertFalse(bar.contains(Vec2(9.0, 0.0)))
    }

    @Test
    fun gridSnapAlignsVisibleTopLeftCorner() {
        val raw = box(1, 10.3, 20.7, 10.0, 4.0)
        val b = raw.translate(snapOffset(raw.bounds(), Length.mm(1))).bounds()
        assertEquals(5.0, b.minX, 1e-9)
        assertEquals(19.0, b.minY, 1e-9)
    }

    @Test
    fun overlappingIdsReportsBothParts() {
        var layout = Layout()
        layout = layout.add(PartSpec("a", Size3.mm(10.0, 10.0, 1.0)), Point.mm(0.0, 0.0)).first
        layout = layout.add(PartSpec("b", Size3.mm(10.0, 10.0, 1.0)), Point.mm(5.0, 0.0)).first
        layout = layout.add(PartSpec("c", Size3.mm(10.0, 10.0, 1.0)), Point.mm(50.0, 0.0)).first
        assertEquals(setOf(PartId(1), PartId(2)), layout.overlappingIds())
        assertEquals(PartId(2), layout.topmostAt(Vec2(3.0, 0.0))?.id)
    }
}

class HistoryTest {
    @Test
    fun previewThenCommitIsOneStep() {
        val h = History(0).push(1).preview(2).preview(3).preview(4).commit()
        assertEquals(4, h.present)
        assertEquals(1, h.undo().present)
        assertEquals(0, h.undo().undo().present)
        assertEquals(4, h.undo().redo().present)
    }

    @Test
    fun previewBackToStartLeavesNoStep() {
        val h = History(0).push(1).preview(5).preview(1).commit()
        assertEquals(0, h.undo().present)
    }

    @Test
    fun newEditClearsRedo() {
        val h = History(0).push(1).undo().push(2)
        assertFalse(h.canRedo)
        assertEquals(0, h.undo().present)
    }

    @Test
    fun cancelPreviewRestores() {
        assertEquals(1, History(0).push(1).preview(9).cancelPreview().present)
    }
}

class CalibrationTest {
    @Test
    fun cardAndRulerAgree() {
        val card = Calibration.fromCard(323.5)
        val ruler = Calibration.fromRuler(377.95, Length.mm(100))
        assertTrue(abs(card.pxPerMm - 3.779) < 0.001)
        assertTrue(abs(ruler.pxPerMm - 3.7795) < 0.0001)
    }
}
