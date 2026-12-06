package com.kant.tide.data

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min

fun interpolateHeight(extremes: List<Extreme>, at: ZonedDateTime): Double? {
    if (extremes.isEmpty()) return null
    val sorted = if (extremes.size < 2 || extremes.first().time <= extremes.last().time) extremes else extremes.sortedBy { it.time }
    if (at.isBefore(sorted.first().time) || at.isAfter(sorted.last().time)) return null
    val nextIdx = sorted.indexOfFirst { !it.time.isBefore(at) }
    if (nextIdx <= 0) return sorted[0].heightM
    val a = sorted[nextIdx - 1]
    val b = sorted[nextIdx]
    val total = Duration.between(a.time, b.time).toMillis().toDouble()
    if (total <= 0.0) return b.heightM
    val u = (Duration.between(a.time, at).toMillis() / total).coerceIn(0.0, 1.0)
    val w = (1.0 - cos(Math.PI * u)) / 2.0
    return a.heightM + (b.heightM - a.heightM) * w
}

fun isRising(extremes: List<Extreme>, at: ZonedDateTime): Boolean? {
    val sorted = extremes.sortedBy { it.time }
    val next = sorted.firstOrNull { it.time.isAfter(at) } ?: return null
    val prev = sorted.lastOrNull { !it.time.isAfter(at) }
    return if (prev == null) next.type == ExtremeType.HIGH else next.heightM > prev.heightM
}

fun nextOfType(extremes: List<Extreme>, at: ZonedDateTime, type: ExtremeType): Extreme? =
    extremes.sortedBy { it.time }.firstOrNull { it.time.isAfter(at) && it.type == type }

fun formatCountdown(from: ZonedDateTime, to: ZonedDateTime): String {
    val d = Duration.between(from, to)
    if (d.isNegative) return "—"
    val h = d.toHours()
    val m = d.toMinutes() % 60
    return if (h > 0) "${h}小时${m}分" else "${m}分钟"
}

fun sampleCurve(
    extremes: List<Extreme>,
    day: LocalDate,
    stepMinutes: Int = 8,
): List<Pair<ZonedDateTime, Double>> {
    val start = day.atStartOfDay(GST)
    val end = start.plusDays(1)
    val out = ArrayList<Pair<ZonedDateTime, Double>>(200)
    var t = start
    while (t.isBefore(end)) {
        interpolateHeight(extremes, t)?.let { out.add(t to it) }
        t = t.plusMinutes(stepMinutes.toLong())
    }
    interpolateHeight(extremes, end.minusSeconds(1))?.let { out.add(end.minusSeconds(1) to it) }
    return out
}

fun dayRange(day: DayForecast): Pair<Double, Double>? {
    if (day.extremes.isEmpty()) return null
    return day.extremes.minOf { it.heightM } to day.extremes.maxOf { it.heightM }
}

fun isNightTime(day: DayForecast, time: LocalTime): Boolean =
    time.isBefore(day.sunrise) || !time.isBefore(day.sunset)

fun nightLows(day: DayForecast): List<Extreme> =
    day.extremes.filter { it.type == ExtremeType.LOW && isNightTime(day, it.time.toLocalTime()) }

fun bestNightLow(day: DayForecast): Extreme? = nightLows(day).minByOrNull { it.heightM }

/** General advice: a relatively low tide after sunset or before sunrise. */
fun isGoodCrabWindow(day: DayForecast, extreme: Extreme, maxHeight: Double = 0.55): Boolean =
    extreme.type == ExtremeType.LOW &&
        extreme.heightM <= maxHeight &&
        isNightTime(day, extreme.time.toLocalTime())

enum class TideCycle { SPRING, NEAP, TO_SPRING, TO_NEAP }

data class CycleInfo(val cycle: TideCycle, val labelZh: String, val labelEn: String)

fun classifyCycle(date: LocalDate): CycleInfo {
    val noon = date.atTime(12, 0).atZone(GST).toInstant()
    val age = moonAgeDays(noon)
    val syn = SYNODIC_DAYS
    fun dist(target: Double): Double {
        val d = abs(age - target) % syn
        return min(d, syn - d)
    }
    val dSpring = min(dist(0.0), dist(syn / 2.0))
    val dNeap = min(dist(syn / 4.0), dist(3.0 * syn / 4.0))
    return when {
        dSpring <= 3.0 -> CycleInfo(TideCycle.SPRING, "大潮", "Spring")
        dNeap <= 2.4 -> CycleInfo(TideCycle.NEAP, "小潮", "Neap")
        dSpring < dNeap -> CycleInfo(TideCycle.TO_NEAP, "趋向小潮", "Toward neap")
        else -> CycleInfo(TideCycle.TO_SPRING, "趋向大潮", "Toward spring")
    }
}

data class CyclePeriod(
    val start: LocalDate,
    val end: LocalDate,
    val cycle: TideCycle,
    val labelZh: String,
)

fun upcomingPeriods(days: List<DayForecast>, from: LocalDate): List<CyclePeriod> {
    val relevant = days.filter { !it.date.isBefore(from.minusDays(1)) }
    if (relevant.isEmpty()) return emptyList()
    val periods = mutableListOf<CyclePeriod>()
    var runStart = relevant.first().date
    var runInfo = classifyCycle(runStart)
    var prev = relevant.first()
    for (d in relevant.drop(1)) {
        val info = classifyCycle(d.date)
        if (info.cycle != runInfo.cycle) {
            if (runInfo.cycle == TideCycle.SPRING || runInfo.cycle == TideCycle.NEAP) {
                periods.add(CyclePeriod(runStart, prev.date, runInfo.cycle, runInfo.labelZh))
            }
            runStart = d.date
            runInfo = info
        }
        prev = d
    }
    if (runInfo.cycle == TideCycle.SPRING || runInfo.cycle == TideCycle.NEAP) {
        periods.add(CyclePeriod(runStart, prev.date, runInfo.cycle, runInfo.labelZh))
    }
    return periods.filter { !it.end.isBefore(from) }
}

private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")

fun formatDateZh(date: LocalDate): String {
    val wd = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")[date.dayOfWeek.value - 1]
    return "${date.monthValue}月${date.dayOfMonth}日 $wd"
}

fun formatClock(time: LocalTime): String = time.format(TIME_FMT)

fun formatClock(time: ZonedDateTime): String = time.toLocalTime().format(TIME_FMT)

fun formatHeight(h: Double): String = String.format(Locale.US, "%.2f m", h)

fun formatHeightShort(h: Double): String = String.format(Locale.US, "%.2f", h)
