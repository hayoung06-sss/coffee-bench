package com.hayoung.coffeebench.core

import kotlin.test.Test
import kotlin.test.assertEquals

class LengthTest {
    @Test
    fun storesHundredthsOfMillimetre() {
        assertEquals(8560L, Length.mm(85.6).centiMm)
        assertEquals(Length.mm(85.6), Length.mm(85) + Length.mm(0.6))
    }

    @Test
    fun formatsAsMillimetres() {
        assertEquals("85.60mm", Length.mm(85.6).toString())
        assertEquals("-0.05mm", Length(-5).toString())
    }
}
