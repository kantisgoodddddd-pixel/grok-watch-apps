package com.kant.tide.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

val GST: ZoneId = ZoneId.of("Asia/Dubai")

enum class ExtremeType { HIGH, LOW }

data class Extreme(
    val time: ZonedDateTime,
    val heightM: Double,
    val type: ExtremeType,
)

data class DayForecast(
    val date: LocalDate,
    val sunrise: LocalTime,
    val sunset: LocalTime,
    val extremes: List<Extreme>,
    val source: String,
)

data class Station(
    val nameEn: String,
    val nameZh: String,
    val lat: Double,
    val lon: Double,
    val timezone: String,
    val datum: String,
    val sourceName: String,
    val sourceUrl: String,
    val retrieved: String,
    val coverage: String,
    val note: String,
    val extra: String = "",
)

data class ExtremeData(val time: String, val heightM: Double, val type: ExtremeType)

data class DayData(
    val date: String,
    val sunrise: String,
    val sunset: String,
    val source: String,
    val extremes: List<ExtremeData>,
)

data class TideCatalog(
    val station: Station,
    val days: List<DayForecast>,
) {
    val allExtremes: List<Extreme> = days.flatMap { it.extremes }.sortedBy { it.time }

    fun day(date: LocalDate): DayForecast? = days.find { it.date == date }

    fun indexOf(date: LocalDate): Int {
        val exact = days.indexOfFirst { it.date == date }
        if (exact >= 0) return exact
        if (days.isEmpty()) return 0
        if (date.isBefore(days.first().date)) return 0
        return days.lastIndex
    }

    companion object {
        fun fromData(station: Station, raw: List<DayData>): TideCatalog {
            val days = raw.map { d ->
                val date = LocalDate.parse(d.date)
                DayForecast(
                    date = date,
                    sunrise = LocalTime.parse(d.sunrise),
                    sunset = LocalTime.parse(d.sunset),
                    source = d.source,
                    extremes = d.extremes.map { e ->
                        Extreme(
                            time = date.atTime(LocalTime.parse(e.time)).atZone(GST),
                            heightM = e.heightM,
                            type = e.type,
                        )
                    },
                )
            }
            return TideCatalog(station, days)
        }
    }
}
