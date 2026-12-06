package com.kant.tide

import com.kant.tide.data.EmbeddedTides
import com.kant.tide.data.ExtremeType
import com.kant.tide.data.GST
import com.kant.tide.data.TideCycle
import com.kant.tide.data.classifyCycle
import com.kant.tide.data.formatCountdown
import com.kant.tide.data.interpolateHeight
import com.kant.tide.data.isGoodCrabWindow
import com.kant.tide.data.isRising
import com.kant.tide.data.nextOfType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.cos

class TideMathTest {
    private val catalog = EmbeddedTides.catalog
    private val extras = catalog.allExtremes

    @Test
    fun coverageIsThirtySourcedDays() {
        assertEquals("2026-11-11", catalog.days.first().date.toString())
        assertEquals("2026-12-10", catalog.days.last().date.toString())
        assertEquals(30, catalog.days.size)
        assertEquals(116, extras.size)
        catalog.days.forEach { day ->
            assertTrue("${day.date} should have highs/lows", day.extremes.size >= 3)
            day.extremes.forEach { e ->
                assertTrue("${day.date} height ${e.heightM} out of range", e.heightM in 0.20..2.50)
            }
        }
    }

    @Test
    fun tripDayMatchesPublishedTable() {
        val day = catalog.day(LocalDate.of(2026, 11, 12))!!
        assertEquals(4, day.extremes.size)
        assertEquals(LocalTime.of(3, 42), day.extremes[0].time.toLocalTime())
        assertEquals(1.44, day.extremes[0].heightM, 1e-9)
        assertEquals(ExtremeType.HIGH, day.extremes[0].type)
        assertEquals(LocalTime.of(7, 50), day.extremes[1].time.toLocalTime())
        assertEquals(1.18, day.extremes[1].heightM, 1e-9)
        assertEquals(ExtremeType.LOW, day.extremes[1].type)
        assertEquals(LocalTime.of(14, 16), day.extremes[2].time.toLocalTime())
        assertEquals(2.08, day.extremes[2].heightM, 1e-9)
        assertEquals(LocalTime.of(21, 46), day.extremes[3].time.toLocalTime())
        assertEquals(0.49, day.extremes[3].heightM, 1e-9)
        assertEquals("06:36", day.sunrise.toString().substring(0, 5))
        assertEquals("17:36", day.sunset.toString().substring(0, 5))
        assertTrue(isGoodCrabWindow(day, day.extremes[3]))
    }

    @Test
    fun midpointEqualsAverageOfNeighbors() {
        val a = extras.first { it.time.toLocalDate() == LocalDate.of(2026, 11, 12) && it.type == ExtremeType.HIGH && it.time.hour == 14 }
        val b = extras.first { it.time.toLocalDate() == LocalDate.of(2026, 11, 12) && it.type == ExtremeType.LOW && it.time.hour == 21 }
        val mid = a.time.plusSeconds(java.time.Duration.between(a.time, b.time).seconds / 2)
        val h = interpolateHeight(extras, mid)!!
        assertEquals((a.heightM + b.heightM) / 2.0, h, 1e-6)
    }

    @Test
    fun sixteenHundredOnTripDayIsFallingTowardNightLow() {
        val at = ZonedDateTime.of(2026, 11, 12, 16, 0, 0, 0, GST)
        assertEquals(false, isRising(extras, at))
        val nextLow = nextOfType(extras, at, ExtremeType.LOW)!!
        assertEquals(LocalTime.of(21, 46), nextLow.time.toLocalTime())
        assertEquals(0.49, nextLow.heightM, 1e-9)
        val nextHigh = nextOfType(extras, at, ExtremeType.HIGH)!!
        assertEquals(LocalDate.of(2026, 11, 13), nextHigh.time.toLocalDate())
        assertEquals(LocalTime.of(4, 20), nextHigh.time.toLocalTime())
        val h = interpolateHeight(extras, at)!!
        // Cosine interpolation between 14:16/2.08 and 21:46/0.49
        val t1 = ZonedDateTime.of(2026, 11, 12, 14, 16, 0, 0, GST)
        val t2 = ZonedDateTime.of(2026, 11, 12, 21, 46, 0, 0, GST)
        val u = java.time.Duration.between(t1, at).toMillis().toDouble() /
            java.time.Duration.between(t1, t2).toMillis()
        val expected = 2.08 + (0.49 - 2.08) * (1 - cos(Math.PI * u)) / 2
        assertEquals(expected, h, 1e-6)
        assertTrue(h < 2.08 && h > 0.49)
        assertEquals("5小时46分", formatCountdown(at, nextLow.time))
    }

    @Test
    fun doesNotInventHeightOutsidePublishedExtrema() {
        val before = extras.first().time.minusMinutes(1)
        val after = extras.last().time.plusMinutes(1)
        assertNull(interpolateHeight(extras, before))
        assertNull(interpolateHeight(extras, after))
        assertNotNull(interpolateHeight(extras, extras.first().time))
        assertNotNull(interpolateHeight(extras, extras.last().time))
    }

    @Test
    fun springAndNeapAroundKnownMoonPhases() {
        assertEquals(TideCycle.SPRING, classifyCycle(LocalDate.of(2026, 11, 10)).cycle)
        assertEquals(TideCycle.SPRING, classifyCycle(LocalDate.of(2026, 11, 12)).cycle)
        assertEquals(TideCycle.NEAP, classifyCycle(LocalDate.of(2026, 11, 17)).cycle)
        assertEquals(TideCycle.SPRING, classifyCycle(LocalDate.of(2026, 11, 25)).cycle)
        assertEquals(TideCycle.NEAP, classifyCycle(LocalDate.of(2026, 12, 2)).cycle)
        assertEquals(TideCycle.SPRING, classifyCycle(LocalDate.of(2026, 12, 9)).cycle)
    }

    @Test
    fun dec10IsFromTidetimeInferredDatum() {
        val day = catalog.day(LocalDate.of(2026, 12, 10))!!
        assertEquals("tidetime.org", day.source)
        assertEquals(0.47, day.extremes.last().heightM, 1e-9)
        assertEquals(1.38, day.extremes[0].heightM, 1e-9)
        assertFalse(catalog.days.any { it.source.isBlank() })
        catalog.days.filter { it.date != day.date }.forEach {
            assertEquals("tide-forecast.com", it.source)
        }
    }
}
