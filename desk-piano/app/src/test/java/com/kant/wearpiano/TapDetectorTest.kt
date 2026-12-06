package com.kant.wearpiano

import com.kant.wearpiano.sensor.TapCalibrator
import com.kant.wearpiano.sensor.TapDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Closed-loop simulation of the watch: accelerometer = gravity + noise + arm motion + physical
 * taps + (optionally) the vibration caused by the app's OWN notes (speaker / haptic), which only
 * starts when the detector fires — exactly the feedback loop that caused the v2 "note storm".
 */
class TapDetectorTest {

    /** Speaker feedback per played note (accelerometer m/s²): attack burst + a hum that lasts the
     *  whole note, mostly on the x axis (as measured on the Watch6 Classic). */
    data class Feedback(
        val onsetAmp: Double = 0.0,
        val sustainAmp: Double = 0.0,
        val noteSec: Double = 1.6,
    )

    /** Impact: damped ring; [bounce] adds a desk bounce 40 ms later and a longer tail. */
    private fun shock(dt: Double, amp: Double, bounce: Boolean): Double {
        // the accelerometer's internal low-pass smears an impact over a few samples at 100 Hz:
        // model it as a ~30 Hz damped ring (measured real taps: jerk 1.8–13 at 100 Hz)
        var v = if (dt < 0 || dt > 0.1) 0.0 else amp * exp(-dt / 0.015) * cos(2 * PI * 30 * dt)
        if (bounce) {
            val d2 = dt - 0.04
            if (d2 in 0.0..0.2) v += amp * 0.5 * exp(-d2 / 0.04) * cos(2 * PI * 35 * d2)
        }
        return v
    }

    private class Result(val taps: List<TapDetector.Tap>, val notes: Int)

    private fun sim(
        d: TapDetector = TapDetector(),
        seconds: Double,
        taps: List<Pair<Double, Double>> = emptyList(),
        hz: Int = 100,
        noise: Double = 0.03,
        motion: (Double) -> DoubleArray = { doubleArrayOf(0.0, 0.0, 0.0) },
        fb: Feedback = Feedback(),
        bounce: Boolean = false,
        screenTaps: List<Double> = emptyList(),
        seed: Int = 1,
    ): Result {
        val r = Random(seed)
        val dtNs = 1_000_000_000L / hz
        val noteTimes = ArrayList<Double>()
        val out = ArrayList<TapDetector.Tap>()
        val pendingScreen = screenTaps.sorted().toMutableList()
        for (i in 0 until (seconds * hz).toInt()) {
            val t = i.toDouble() / hz
            while (pendingScreen.isNotEmpty() && pendingScreen[0] <= t) {   // app plays a note (screen tap)
                pendingScreen.removeAt(0); noteTimes += t; d.onOwnNote(i * dtNs, (fb.noteSec * 1000).toInt())
            }
            val s = taps.sumOf { (tt, a) -> shock(t - tt, a, bounce) }
            var hum = 0.0
            for (nt in noteTimes) {
                val e = t - nt
                if (e < 0 || e > fb.noteSec) continue
                hum += fb.onsetAmp * exp(-e / 0.015) * sin(2 * PI * 37 * e) +
                    fb.sustainAmp * sin(2 * PI * 37 * e + 1) * (0.8 + 0.2 * r.nextDouble())
            }
            val m = motion(t)
            val tap = d.onSample(
                i * dtNs,
                0.3 + m[0] + s * 0.5 + hum + r.nextDouble(-noise, noise),
                0.2 + m[1] + s * 0.3 + hum * 0.2 + r.nextDouble(-noise, noise),
                9.81 + m[2] + s + hum * 0.6 + r.nextDouble(-noise, noise),
            )
            if (tap != null) { out += tap; noteTimes += t; d.onOwnNote(i * dtNs, (fb.noteSec * 1000).toInt()) }   // like PianoApp.playNote
        }
        return Result(out, noteTimes.size)
    }

    private fun hitsNear(taps: List<TapDetector.Tap>, times: List<Double>) =
        times.count { tt -> taps.any { abs(it.timeNs / 1e9 - tt) < 0.03 } }

    // ---------- one tap → one note ----------

    @Test fun eachTapExactlyOnce() {
        val times = listOf(0.5, 1.0, 1.4, 1.9, 2.2)
        val r = sim(seconds = 2.8, taps = times.map { it to 10.0 })
        assertEquals(5, r.taps.size); assertEquals(5, hitsNear(r.taps, times))
    }

    @Test fun deskBounceAndLongRingDoNotDoubleFire() {
        val times = listOf(0.5, 1.2, 1.9)
        for (amp in listOf(2.5, 8.0, 30.0)) {
            val r = sim(seconds = 2.6, taps = times.map { it to amp }, bounce = true)
            assertEquals("amp=$amp", 3, r.taps.size)
        }
    }

    @Test fun stillWristNoTaps() { assertEquals(0, sim(seconds = 20.0).taps.size) }

    @Test fun lightTapCounts() { assertEquals(1, sim(seconds = 1.5, taps = listOf(0.6 to 2.0)).taps.size) }

    @Test fun normalMelodySpeed7PerSecond() {
        val times = (0 until 14).map { 0.4 + it / 7.0 }
        // medium taps (real ones measure jerk 3–13); while our notes sound, the learned speaker
        // hum is subtracted, so the very lightest taps only count in pauses (see lightTapCounts)
        val r = sim(seconds = 2.8, taps = times.map { it to 10.0 })
        println("melody fired=" + r.taps.map { it.timeNs / 1_000_000 } + " expected=" + times)
        assertEquals(14, r.taps.size)
    }

    @Test fun tooFastDoublesAreMergedNotStormed() {
        // two hits 60 ms apart (< refractory) → one note, never more
        assertEquals(1, sim(seconds = 1.5, taps = listOf(0.5 to 8.0, 0.56 to 8.0)).taps.size)
    }

    // ---------- feedback from our own sound / haptics ----------

    @Test fun speakerFeedbackDoesNotRetrigger() {
        // one physical tap; every note the app plays shakes the watch hard (onset burst ~2× a tap
        // threshold) and keeps humming. v2 turned this into a storm; v3 must give exactly 1 note.
        for (fb in listOf(Feedback(onsetAmp = 3.0, sustainAmp = 0.6), Feedback(onsetAmp = 1.0, sustainAmp = 0.75), Feedback(sustainAmp = 0.7, noteSec = 2.0))) {
            val r = sim(seconds = 4.0, taps = listOf(0.6 to 6.0), fb = fb)
            assertEquals("feedback=$fb", 1, r.taps.size)
        }
    }

    @Test fun screenTapNotesDoNotRetrigger() {
        val screen = listOf(0.5, 1.0, 1.5, 2.0, 2.5)
        val r = sim(seconds = 4.0, screenTaps = screen, fb = Feedback(onsetAmp = 2.0, sustainAmp = 0.7))
        assertEquals(0, r.taps.size)
        assertEquals(5, r.notes)
    }

    @Test fun tapsStillCountWhileOwnNotesHum() {
        // notes overlap (sustain); each new tap during the hum must still count — exactly once
        val times = (0 until 8).map { 0.5 + it * 0.3 }
        val r = sim(seconds = 3.5, taps = times.map { it to 4.0 }, fb = Feedback(onsetAmp = 1.0, sustainAmp = 0.7))
        assertEquals(8, r.taps.size); assertEquals(8, hitsNear(r.taps, times))
    }

    @Test fun lowCalibrationStillIgnoresArmMotionLevelShocks() {
        // Kant's old calibration (base 0.96, thrOn 0.76): arm-motion shocks peaking 0.8–1.0 played notes.
        // The absolute floor (1.1) must reject them, while a light real tap (2.0) still counts.
        val det = TapDetector(TapDetector.Config(baseThreshold = 0.96))
        val times = listOf(0.6, 1.4, 2.2, 3.0)
        val r = sim(det, seconds = 4.5, taps = times.map { it to 0.9 } + listOf(3.8 to 2.4))
        assertEquals("taps=${r.taps}", 1, r.taps.size)
    }

    @Test fun oldV2SettingsWouldStorm() {
        // sanity check of the simulation: the v2 behaviour (low threshold, short debounce,
        // no hysteresis/blanking) does storm under the same feedback
        val v2like = TapDetector(TapDetector.Config(baseThreshold = 1.0, sensitivity = 10, debounceMs = 55, rearmRatio = 10.0, blankMs = 0, noiseFactor = 0.0, humMargin = 0.0, minThreshold = 0.0))
        val r = sim(v2like, seconds = 3.0, taps = listOf(0.6 to 6.0), fb = Feedback(onsetAmp = 1.0, sustainAmp = 0.7))
        assertTrue("v2-like taps=${r.taps.size}", r.taps.size >= 3)
    }

    // ---------- arm motion ----------

    @Test fun tapsDuringArmMotionCountOnce() {
        val motion = { t: Double -> doubleArrayOf(0.0, 5 * sin(2 * PI * 3 * t) + 2 * sin(2 * PI * 7 * t), 3 * sin(2 * PI * 1.3 * t)) }
        val times = (0 until 6).map { 0.603 + it * 0.4 }
        val r = sim(seconds = 3.2, taps = times.map { it to 8.0 }, motion = motion)
        println("motion fired=" + r.taps.map { it.timeNs / 1_000_000 } + " expected=" + times)
        assertEquals(6, hitsNear(r.taps, times)); assertEquals(6, r.taps.size)
    }

    @Test fun slowArmRotationIsIgnored() {
        val motion = { t: Double ->
            val a = (t.coerceIn(0.5, 1.5) - 0.5) * PI / 2
            doubleArrayOf(9.81 * sin(a), 0.0, 9.81 * cos(a) - 9.81)
        }
        assertEquals(0, sim(seconds = 2.5, motion = motion).taps.size)
    }

    @Test fun noisyEnvironmentRaisesThresholdInsteadOfStorming() {
        // strong broadband vibration (e.g. on a train): adaptive floor keeps false taps rare
        val r = sim(seconds = 6.0, noise = 0.6, seed = 5)
        assertTrue("false taps=${r.taps.size}", r.taps.size <= 2)
    }

    // ---------- sample-rate independence-ish ----------

    @Test fun works400Hz() {
        val times = listOf(0.5, 0.9, 1.3)
        val r = sim(seconds = 2.0, hz = 400, taps = times.map { it to 8.0 }, fb = Feedback(onsetAmp = 1.0, sustainAmp = 0.3))
        assertEquals(3, r.taps.size)
        assertEquals(0, sim(seconds = 5.0, hz = 400).taps.size)
    }

    // ---------- misc ----------

    @Test fun harderTapIsLouder() {
        val soft = sim(seconds = 1.0, taps = listOf(0.5 to 3.0)).taps.single()
        val hard = sim(seconds = 1.0, taps = listOf(0.5 to 25.0)).taps.single()
        assertTrue(hard.strength > soft.strength)
    }

    @Test fun warmupIgnoresStartupTransient() {
        assertEquals(0, sim(seconds = 1.0, taps = listOf(0.05 to 20.0)).taps.size)
    }

    @Test fun defaults() {
        val c = TapDetector.Config()
        assertEquals(7, c.sensitivity); assertEquals(120, c.debounceMs); assertEquals(false, c.quietGate)
        assertTrue(TapDetector.thresholdFor(c.baseThreshold, c.sensitivity) in 0.9..1.6)
    }

    @Test fun calibrationSetsThresholdBetweenNoiseAndTaps() {
        val c = TapCalibrator(3)
        // feed calibrator with a raw stream (no feedback)
        val hz = 100; val r = Random(2)
        val tapsAt = listOf(1.8 to 6.0, 2.3 to 7.0, 2.8 to 6.5)
        var phase = TapCalibrator.Phase.NOISE
        for (i in 0 until (3.5 * hz).toInt()) {
            val t = i.toDouble() / hz
            val s = tapsAt.sumOf { (tt, a) -> shock(t - tt, a, false) }
            phase = c.onSample(i * (1_000_000_000L / hz), 0.3 + s * 0.5 + r.nextDouble(-0.03, 0.03), 0.2 + s * 0.3 + r.nextDouble(-0.03, 0.03), 9.81 + s + r.nextDouble(-0.03, 0.03))
        }
        assertEquals(TapCalibrator.Phase.DONE, phase)
        val base = c.result; assertNotNull(base)
        assertEquals(3, sim(TapDetector(TapDetector.Config(baseThreshold = base!!)), seconds = 2.5, taps = listOf(0.6 to 6.0, 1.2 to 6.0, 1.8 to 6.0)).taps.size)
        assertEquals(0, sim(TapDetector(TapDetector.Config(baseThreshold = base)), seconds = 5.0, seed = 4).taps.size)
    }

    @Test fun thresholdScalesWithSensitivity() {
        assertEquals(2.0, TapDetector.thresholdFor(1.0, 1), 1e-9)
        assertEquals(0.5, TapDetector.thresholdFor(1.0, 10), 1e-9)
    }
}
