package com.kant.tide

import com.kant.tide.data.GST
import com.kant.tide.data.moonIllumination
import com.kant.tide.data.moonPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class MoonTest {
    @Test
    fun matchesPublishedPhasesForLate2026() {
        val newMoon = moonPhase(ZonedDateTime.of(2026, 11, 10, 12, 0, 0, 0, GST).toInstant())
        assertTrue("expected new moon, got ${newMoon.nameEn} ${newMoon.illumination}", newMoon.illumination < 0.05)
        assertEquals("New", newMoon.nameEn)

        val firstQ = moonPhase(ZonedDateTime.of(2026, 11, 17, 12, 0, 0, 0, GST).toInstant())
        assertEquals("First Quarter", firstQ.nameEn)
        assertTrue(absish(firstQ.illumination, 0.50) < 0.08)

        val full = moonPhase(ZonedDateTime.of(2026, 11, 25, 12, 0, 0, 0, GST).toInstant())
        assertEquals("Full", full.nameEn)
        assertTrue(full.illumination > 0.97)

        val lastQ = moonPhase(ZonedDateTime.of(2026, 12, 2, 12, 0, 0, 0, GST).toInstant())
        assertEquals("Last Quarter", lastQ.nameEn)

        val nextNew = moonPhase(ZonedDateTime.of(2026, 12, 9, 12, 0, 0, 0, GST).toInstant())
        assertEquals("New", nextNew.nameEn)
        assertTrue(moonIllumination(ZonedDateTime.of(2026, 12, 9, 12, 0, 0, 0, GST).toInstant()) < 0.02)
    }

    private fun absish(a: Double, b: Double) = kotlin.math.abs(a - b)
}
