package com.kirana.fefoguard.ui.util

import org.junit.Assert.assertEquals
import org.junit.Test

class RupeesFormatTest {
    @Test
    fun `amounts below a thousand match plain two-decimal formatting`() {
        assertEquals("₹0.00", Rupees.format(0.0))
        assertEquals("₹2.55", Rupees.format(2.55))
        assertEquals("₹100.00", Rupees.format(100.0))
        assertEquals("₹999.99", Rupees.format(999.99))
    }

    @Test
    fun `indian digit grouping`() {
        assertEquals("₹1,000.00", Rupees.format(1000.0))
        assertEquals("₹12,345.50", Rupees.format(12345.5))
        assertEquals("₹1,23,456.00", Rupees.format(123456.0))
        assertEquals("₹12,34,567.89", Rupees.format(1234567.89))
        assertEquals("₹1,00,00,000.00", Rupees.format(10_000_000.0))
    }

    @Test
    fun `negatives put the sign before the symbol`() {
        assertEquals("-₹15.00", Rupees.format(-15.0))
        assertEquals("-₹1,500.25", Rupees.format(-1500.25))
    }

    @Test
    fun `display rounding is half up to paise`() {
        assertEquals("₹2.56", Rupees.format(2.555))
        assertEquals("₹0.01", Rupees.format(0.005))
    }

    @Test
    fun `compact labels`() {
        assertEquals("₹950", Rupees.compact(950.0))
        assertEquals("₹12.4K", Rupees.compact(12_400.0))
        assertEquals("₹3.2L", Rupees.compact(3_20_000.0))
        assertEquals("₹1.1Cr", Rupees.compact(1_10_00_000.0))
    }

    @Test
    fun `custom symbol and whole rupees`() {
        assertEquals("Rs 1,200", Rupees.whole(1200.4, "Rs "))
    }
}
