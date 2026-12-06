package com.kant.tide.data

import java.time.Instant
import kotlin.math.PI
import kotlin.math.cos

/** Mean synodic month in days. */
const val SYNODIC_DAYS = 29.530588853

/** New Moon 2000-01-06 18:14 UTC = JD 2451550.259722 (standard astronomical epoch). */
private const val REF_NEW_MOON_JD = 2451550.259722

fun unixToJd(instant: Instant): Double = instant.epochSecond / 86400.0 + 2440587.5

fun moonAgeDays(instant: Instant): Double {
    val age = (unixToJd(instant) - REF_NEW_MOON_JD) % SYNODIC_DAYS
    return if (age < 0) age + SYNODIC_DAYS else age
}

fun moonIllumination(instant: Instant): Double {
    val age = moonAgeDays(instant)
    return (1.0 - cos(2.0 * PI * age / SYNODIC_DAYS)) / 2.0
}

data class MoonPhase(
    val ageDays: Double,
    val illumination: Double,
    val nameZh: String,
    val nameEn: String,
)

fun moonPhase(instant: Instant): MoonPhase {
    val age = moonAgeDays(instant)
    val illum = moonIllumination(instant)
    val (zh, en) = when {
        age < 1.85 || age >= 27.68 -> "新月" to "New"
        age < 5.53 -> "娥眉月" to "Waxing Crescent"
        age < 9.22 -> "上弦月" to "First Quarter"
        age < 12.91 -> "盈凸月" to "Waxing Gibbous"
        age < 16.61 -> "满月" to "Full"
        age < 20.30 -> "亏凸月" to "Waning Gibbous"
        age < 23.99 -> "下弦月" to "Last Quarter"
        else -> "残月" to "Waning Crescent"
    }
    return MoonPhase(age, illum, zh, en)
}
