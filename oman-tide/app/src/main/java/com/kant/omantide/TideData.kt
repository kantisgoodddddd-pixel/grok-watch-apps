package com.kant.omantide

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos

/** One published high/low prediction. */
data class Extreme(val epochMs: Long, val high: Boolean, val h: Double)

/** A tide station + the beach it is shown for. Swap by adding another Station and pointing CURRENT at it. */
data class Station(
    val beachZh: String, val beachEn: String, val stationEn: String,
    val lat: Double, val lon: Double, val zone: ZoneId,
    val source: String, val datum: String, val extremes: List<Extreme>,
)

object Stations {
    private val GST: ZoneId = ZoneId.of("Asia/Muscat")
    private fun E(t: String, high: Boolean, h: Double) =
        Extreme(LocalDateTime.parse(t).atZone(GST).toInstant().toEpochMilli(), high, h)

    /** tide-forecast.com "Muscat, Oman" predictions, retrieved 2026-11-26, times +04, datum MLLW. */
    val MUSCAT = Station(
        beachZh = "古鲁姆海滩", beachEn = "Qurum Beach, Muscat", stationEn = "Muscat",
        lat = 23.62, lon = 58.60, zone = GST,
        source = "tide-forecast.com (Muscat, Oman)", datum = "MLLW",
        extremes = listOf(
        E("2026-11-26T04:13", false, 1.67),
        E("2026-11-26T09:29", true, 2.72),
        E("2026-11-26T16:22", false, 0.04),
        E("2026-11-26T23:36", true, 2.98),
        E("2026-11-27T05:04", false, 1.68),
        E("2026-11-27T10:16", true, 2.64),
        E("2026-11-27T17:09", false, 0.14),
        E("2026-11-28T00:26", true, 2.92),
        E("2026-11-28T06:00", false, 1.67),
        E("2026-11-28T11:07", true, 2.51),
        E("2026-11-28T17:59", false, 0.34),
        E("2026-11-29T01:17", true, 2.85),
        E("2026-11-29T07:04", false, 1.63),
        E("2026-11-29T12:06", true, 2.33),
        E("2026-11-29T18:52", false, 0.6),
        E("2026-11-30T02:11", true, 2.77),
        E("2026-11-30T08:17", false, 1.54),
        E("2026-11-30T13:21", true, 2.14),
        E("2026-11-30T19:50", false, 0.89),
        E("2026-12-01T03:05", true, 2.69),
        E("2026-12-01T09:35", false, 1.39),
        E("2026-12-01T15:05", true, 2.01),
        E("2026-12-01T20:57", false, 1.18),
        E("2026-12-02T03:59", true, 2.63),
        E("2026-12-02T10:47", false, 1.18),
        E("2026-12-02T17:05", true, 2.03),
        E("2026-12-02T22:11", false, 1.43),
        E("2026-12-03T04:50", true, 2.58),
        E("2026-12-03T11:46", false, 0.97),
        E("2026-12-03T18:39", true, 2.18),
        E("2026-12-03T23:27", false, 1.6),
        E("2026-12-04T05:37", true, 2.54),
        E("2026-12-04T12:36", false, 0.77),
        E("2026-12-04T19:46", true, 2.35),
        E("2026-12-05T00:36", false, 1.71),
        E("2026-12-05T06:18", true, 2.5),
        E("2026-12-05T13:19", false, 0.62),
        E("2026-12-05T20:37", true, 2.5),
        E("2026-12-06T01:35", false, 1.75),
        E("2026-12-06T06:54", true, 2.48),
        E("2026-12-06T13:58", false, 0.51),
        E("2026-12-06T21:18", true, 2.6),
        E("2026-12-07T02:26", false, 1.77),
        E("2026-12-07T07:28", true, 2.46),
        E("2026-12-07T14:34", false, 0.45),
        E("2026-12-07T21:53", true, 2.66),
        E("2026-12-08T03:10", false, 1.78),
        E("2026-12-08T08:00", true, 2.44),
        E("2026-12-08T15:08", false, 0.42),
        E("2026-12-08T22:24", true, 2.69),
        E("2026-12-09T03:50", false, 1.77),
        E("2026-12-09T08:33", true, 2.43),
        E("2026-12-09T15:42", false, 0.43),
        E("2026-12-09T22:52", true, 2.7),
        E("2026-12-10T04:28", false, 1.77),
        E("2026-12-10T09:06", true, 2.41),
        E("2026-12-10T16:13", false, 0.47),
        E("2026-12-10T23:20", true, 2.7),
        E("2026-12-11T05:06", false, 1.77),
        E("2026-12-11T09:41", true, 2.38),
        E("2026-12-11T16:44", false, 0.53),
        E("2026-12-11T23:48", true, 2.7),
        E("2026-12-12T05:44", false, 1.77),
        E("2026-12-12T10:17", true, 2.32),
        E("2026-12-12T17:12", false, 0.62),
        E("2026-12-13T00:19", true, 2.68),
        E("2026-12-13T06:24", false, 1.75),
        E("2026-12-13T10:56", true, 2.24),
        E("2026-12-13T17:40", false, 0.73),
        E("2026-12-14T00:51", true, 2.67),
        E("2026-12-14T07:06", false, 1.71),
        E("2026-12-14T11:40", true, 2.14),
        E("2026-12-14T18:08", false, 0.87),
        E("2026-12-15T01:24", true, 2.64),
        E("2026-12-15T07:53", false, 1.64),
        E("2026-12-15T12:33", true, 2.04),
        E("2026-12-15T18:40", false, 1.03),
        E("2026-12-16T01:58", true, 2.62),
        E("2026-12-16T08:44", false, 1.51),
        E("2026-12-16T13:41", true, 1.95),
        E("2026-12-16T19:19", false, 1.22),
        E("2026-12-17T02:35", true, 2.59),
        E("2026-12-17T09:37", false, 1.35),
        E("2026-12-17T15:09", true, 1.92),
        E("2026-12-17T20:11", false, 1.43),
        E("2026-12-18T03:15", true, 2.56),
        E("2026-12-18T10:29", false, 1.14),
        E("2026-12-18T16:48", true, 1.99),
        E("2026-12-18T21:23", false, 1.63),
        E("2026-12-19T04:00", true, 2.55),
        E("2026-12-19T11:20", false, 0.9),
        E("2026-12-19T18:18", true, 2.17),
        E("2026-12-19T22:49", false, 1.79),
        E("2026-12-20T04:50", true, 2.55),
        E("2026-12-20T12:10", false, 0.65),
        E("2026-12-20T19:26", true, 2.39),
        E("2026-12-21T00:12", false, 1.86),
        E("2026-12-21T05:44", true, 2.57),
        E("2026-12-21T13:00", false, 0.41),
        E("2026-12-21T20:22", true, 2.61),
        E("2026-12-22T01:23", false, 1.87),
        E("2026-12-22T06:40", true, 2.61),
        E("2026-12-22T13:49", false, 0.21),
        E("2026-12-22T21:11", true, 2.79),
        E("2026-12-23T02:23", false, 1.83),
        E("2026-12-23T07:36", true, 2.65),
        E("2026-12-23T14:38", false, 0.07),
        E("2026-12-23T21:58", true, 2.92),
        E("2026-12-24T03:18", false, 1.76),
        E("2026-12-24T08:31", true, 2.68),
        E("2026-12-24T15:26", false, 0.01),
        E("2026-12-24T22:43", true, 3.0)
        )
    )
    val CURRENT = MUSCAT
}

/** Art calibration for the Gemini aerial pair (480-px art space, transect x=216).
 *  Scale is an assumption (~0.5 m per art px): the "receded" figure is illustrative, not surveyed. */
object Art {
    const val STEP_M = 0.3
    const val STEPS = 11
    const val FULL_M = 3.0
    const val TRANSECT_X = 216f
    const val HIGH_LINE_Y = 236.5f
    const val PX_PER_M = 0.8f
    val WATERLINE_Y = floatArrayOf(159.0f, 160.0f, 162.5f, 164.5f, 167.0f, 169.5f, 171.5f, 174.0f, 176.0f, 178.5f, 181.0f, 183.0f, 185.5f, 188.0f, 190.5f, 193.0f, 195.5f, 197.5f, 200.0f, 202.0f, 204.5f, 207.0f, 209.0f, 211.0f, 213.5f, 215.5f, 217.5f, 219.5f, 222.0f, 224.0f, 244.0f)
    /** crab hotspots (x,y) and the tide fraction at which each gets covered */
    val HOT = arrayOf(floatArrayOf(330f, 232f), floatArrayOf(80f, 258f))
    val HOT_E = floatArrayOf(0.599f, 0.813f)
    fun waterlineY(h: Double): Float {
        val x = (h / FULL_M * 30).coerceIn(0.0, 30.0)
        val i = x.toInt().coerceAtMost(29); val t = (x - i).toFloat()
        return WATERLINE_Y[i] * (1 - t) + WATERLINE_Y[i + 1] * t
    }
    fun recededMeters(h: Double): Int = ((HIGH_LINE_Y - waterlineY(h)) / PX_PER_M).toInt().coerceAtLeast(0)
    /** 0 = dry, 1 = covering soon, 2 = under water */
    fun hotState(i: Int, h: Double): Int { val f = h / FULL_M; return if (f < HOT_E[i] - 0.12) 0 else if (f < HOT_E[i] - 0.02) 1 else 2 }
}

object Tide {
    val st get() = Stations.CURRENT
    fun coverage(): Pair<Long, Long> = st.extremes.first().epochMs to st.extremes.last().epochMs

    /** Cosine interpolation between neighbouring extremes. null outside the table. */
    fun heightAt(t: Long): Double? {
        val ex = st.extremes
        for (i in 0 until ex.size - 1) {
            val a = ex[i]; val b = ex[i + 1]
            if (t in a.epochMs..b.epochMs) {
                val f = (t - a.epochMs).toDouble() / (b.epochMs - a.epochMs)
                return b.h + (a.h - b.h) * (1 + cos(PI * f)) / 2
            }
        }
        return null
    }
    fun rising(t: Long): Boolean? = next(t, null)?.high
    fun next(t: Long, high: Boolean?): Extreme? = st.extremes.firstOrNull { it.epochMs > t && (high == null || it.high == high) }

    /** 0 falling, 1 rising, 2 slack (within SLACK_MIN of a turn) */
    const val SLACK_MIN = 20
    data class State(val kind: Int, val chip: String, val sub: String)
    fun state(t: Long): State? {
        heightAt(t) ?: return null
        val nx = next(t, null) ?: return null
        val prev = st.extremes.lastOrNull { it.epochMs <= t }
        val fmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
        fun hm(e: Extreme) = fmt.format(java.time.Instant.ofEpochMilli(e.epochMs).atZone(st.zone))
        fun name(e: Extreme) = if (e.high) "满潮" else "干潮"
        val toNext = ((nx.epochMs - t) / 60_000L).toInt()
        val fromPrev = prev?.let { ((t - it.epochMs) / 60_000L).toInt() } ?: 9999
        if (toNext <= SLACK_MIN) return State(2, "平潮 ≈", "${name(nx)} ${hm(nx)} · 之后转${if (nx.high) "落" else "涨"}")
        if (fromPrev <= SLACK_MIN && prev != null) return State(2, "平潮 ≈", "${name(prev)} ${hm(prev)} · 正转${if (prev.high) "落" else "涨"}")
        val dur = if (toNext >= 60) "${toNext / 60}小时${toNext % 60}分" else "$toNext 分钟"
        return if (nx.high) State(1, "涨潮中 ↑", "还有 $dur 到满潮") else State(0, "落潮中 ↓", "还有 $dur 到干潮")
    }

    const val CRAB_MAX_H = 0.6
    /** Periods where predicted height <= CRAB_MAX_H (a tide-based 'good window', not a guarantee). */
    fun crabWindow(t: Long): Pair<Long, Long>? {
        val step = 5 * 60_000L
        val h = heightAt(t) ?: return null
        var s = t
        if (h > CRAB_MAX_H) {
            // find next start within 24 h
            var x = t; val end = t + 24 * 3600_000L
            while (x < end && (heightAt(x) ?: return null) > CRAB_MAX_H) x += step
            if (x >= end) return null
            s = x
        } else {
            while ((heightAt(s - step) ?: 9.0) <= CRAB_MAX_H) s -= step
        }
        var e = s
        while ((heightAt(e + step) ?: 9.0) <= CRAB_MAX_H) e += step
        return s to e
    }
}
