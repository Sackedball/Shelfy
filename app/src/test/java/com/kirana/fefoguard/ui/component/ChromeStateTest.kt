package com.kirana.fefoguard.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Collapse logic without a coroutine scope (settles snap), so it runs on the JVM. */
class ChromeStateTest {
    @Test
    fun `collapse follows scroll distance continuously`() {
        val s = ChromeState(thresholdPx = 100f, collapseRangePx = 200f)
        s.onScrolled(150f)
        assertEquals(0.75f, s.collapse, 0.0001f)
        s.onScrolled(-50f)
        assertEquals(0.5f, s.collapse, 0.0001f)
    }

    @Test
    fun `bar is always available near the top`() {
        val s = ChromeState(thresholdPx = 100f, collapseRangePx = 50f)
        s.onScrolled(40f)
        assertTrue(s.collapse <= 0.4f + 0.0001f)
        s.onScrollEnd(5_000f)
        assertEquals(0f, s.collapse, 0.0001f)
    }

    @Test
    fun `release settles by velocity then by position`() {
        val s = ChromeState(thresholdPx = 100f, collapseRangePx = 400f)
        s.onScrolled(300f) // 0.75
        s.onScrollEnd(-2_000f) // flung back up
        assertEquals(0f, s.collapse, 0.0001f)
        s.onScrolled(300f)
        s.onScrollEnd(0f)
        assertEquals(1f, s.collapse, 0.0001f)
    }

    @Test
    fun `reduced motion keeps the bar expanded`() {
        val s = ChromeState(thresholdPx = 100f)
        s.collapseEnabled = false
        s.onScrolled(10_000f)
        assertEquals(0f, s.collapse, 0.0001f)
        assertEquals(10_000f, s.scrollPx, 0.0001f)
    }

    @Test
    fun `collapse phases are ordered so accessories touch the bar before it contracts`() {
        // At the moment the accessories are half-way into the bar's row, the bar is still wide.
        val p = 0.45f
        assertTrue(CollapsePhases.drop(p) > 0.45f)
        assertTrue(CollapsePhases.bar(p) < 0.15f)
        assertEquals(1f, CollapsePhases.drop(1f), 0.0001f)
        assertEquals(1f, CollapsePhases.bar(1f), 0.0001f)
        assertEquals(0f, CollapsePhases.labels(0f), 0.0001f)
    }
}
