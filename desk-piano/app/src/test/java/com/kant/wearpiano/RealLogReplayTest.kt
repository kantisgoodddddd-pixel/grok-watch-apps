package com.kant.wearpiano

import com.kant.wearpiano.sensor.TapDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Replays raw accelerometer logs recorded on Kant's Galaxy Watch6 Classic (100 Hz).
 *
 * watch6_screen_taps_no_touch.csv: 6 notes started by `adb shell input tap` (nobody tapping the
 * desk). The speaker hum of each note made the earlier build fire 9 extra notes (a chain).
 * The CSV marks where a note was played on the (lagging) processing timeline; the real start in
 * sensor time is t + lag_ms. The new detector must fire 0 times.
 *
 * watch6_session1.csv: Kant really tapping (no lag column → own notes unknown). Every strong
 * tap (jerk ≥ 3) must be detected.
 */
class RealLogReplayTest {
    private data class Row(val t: Long, val x: Double, val y: Double, val z: Double, val jerk: Double, val ev: String, val lag: Long)

    private fun load(name: String): List<Row> {
        val text = javaClass.classLoader!!.getResource("sensorlogs/$name")!!.readText()
        return text.lines().drop(1).filter { it.isNotBlank() }.map { l ->
            val c = l.split(',')
            Row(c[0].toLong(), c[1].toDouble(), c[2].toDouble(), c[3].toDouble(), c[4].toDouble(), c.getOrElse(8) { "" }, c.getOrNull(9)?.toLongOrNull() ?: 0)
        }
    }

    @Test fun ownSpeakerHumNeverTriggers() {
        val rows = load("watch6_screen_taps_no_touch.csv")
        // every note the old build really played (6 screen taps + its 9 false sensor triggers):
        // the sound — and its hum in the recording — was there, so announce it
        val noteAt = ArrayList<Long>()
        for (r in rows) if (r.ev == "NOTE") noteAt += r.t + r.lag
        noteAt.sort()
        val d = TapDetector()
        val fired = ArrayList<Long>()
        var k = 0
        for (r in rows) {
            while (k < noteAt.size && noteAt[k] <= r.t) { d.onOwnNote(noteAt[k] * 1_000_000, 1700); k++ }
            val tap = d.onSample(r.t * 1_000_000, r.x, r.y, r.z)
            if (tap != null) fired += tap.timeNs / 1_000_000
        }
        println("notes=$noteAt fired=$fired hum=${d.humLevel}")
        assertTrue("fired on own hum: $fired", fired.isEmpty())
    }

    @Test fun realStrongTapsDetected() {
        val rows = load("watch6_session1.csv")
        val d = TapDetector()
        val fired = ArrayList<Long>()
        for (r in rows) {
            val tap = d.onSample(r.t * 1_000_000, r.x, r.y, r.z)
            if (tap != null) { fired += tap.timeNs / 1_000_000; d.onOwnNote(tap.timeNs, 1700) }
        }
        val strong = ArrayList<Long>()
        for (r in rows) if (r.jerk >= 3.0 && r.t > 300 && (strong.isEmpty() || r.t - strong.last() > 150)) strong += r.t
        println("session1 fired=$fired strong=$strong")
        for (s in strong) assertTrue("strong tap at $s missed (fired=$fired)", fired.any { kotlin.math.abs(it - s) <= 40 })
    }
}
