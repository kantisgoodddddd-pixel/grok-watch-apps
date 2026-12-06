package com.kant.tide

import com.kant.tide.data.cardinalZh
import com.kant.tide.data.formatDistance
import com.kant.tide.data.haversineMeters
import com.kant.tide.data.initialBearingDeg
import com.kant.tide.data.lerpAngle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GeoTest {
    @Test
    fun northFromMinaZayed() {
        val dist = haversineMeters(24.50, 54.38, 24.52, 54.38)
        assertTrue("expected ~2226 m, got $dist", abs(dist - 2224.0) < 30.0)
        val brg = initialBearingDeg(24.50, 54.38, 24.52, 54.38)
        assertTrue("expected ~0°, got $brg", brg < 2.0 || brg > 358.0)
        assertEquals("北", cardinalZh(brg.toFloat()))
    }

    @Test
    fun formatAndLerp() {
        assertEquals("123 米", formatDistance(123.4))
        assertEquals("1.2 公里", formatDistance(1234.0))
        val turned = lerpAngle(350f, 10f, 0.5f)
        assertTrue("got $turned", turned < 5f || turned > 355f)
    }
}
