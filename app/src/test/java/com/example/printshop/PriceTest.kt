package com.example.printshop

import org.junit.Assert.assertEquals
import org.junit.Test

class PriceTest {
    @Test
    fun totalMultipliesThePriceByTheQuantity() {
        assertEquals("$36.00", orderTotal("$12.00", 3))
        assertEquals("$1.50", orderTotal("$.50", 3))
        assertEquals("$2400.00", orderTotal("$1,200", 2))
        assertEquals("25,00 €", orderTotal("12,50 €", 2))
        assertEquals("$24.00", orderTotal("$12 - $15", 2))
        assertEquals("Ask me", orderTotal("Ask me", 2))
    }
}
