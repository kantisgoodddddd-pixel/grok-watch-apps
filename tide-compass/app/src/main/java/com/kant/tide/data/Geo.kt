package com.kant.tide.data

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class SavedPoint(
    val id: String,
    val labelZh: String,
    val lat: Double,
    val lon: Double,
    val savedAtMs: Long,
)

fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6_371_000.0
    val p1 = Math.toRadians(lat1)
    val p2 = Math.toRadians(lat2)
    val dp = Math.toRadians(lat2 - lat1)
    val dl = Math.toRadians(lon2 - lon1)
    val a = sin(dp / 2).pow(2) + cos(p1) * cos(p2) * sin(dl / 2).pow(2)
    return 2 * r * atan2(sqrt(a), sqrt(1 - a))
}

fun initialBearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val p1 = Math.toRadians(lat1)
    val p2 = Math.toRadians(lat2)
    val dl = Math.toRadians(lon2 - lon1)
    val y = sin(dl) * cos(p2)
    val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
    return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
}

fun formatDistance(meters: Double): String =
    if (meters < 1000) "${meters.roundToInt()} 米"
    else String.format(java.util.Locale.US, "%.1f 公里", meters / 1000.0)

fun lerpAngle(from: Float, to: Float, t: Float): Float {
    var d = (to - from) % 360f
    if (d > 180f) d -= 360f
    if (d < -180f) d += 360f
    var r = (from + t * d) % 360f
    if (r < 0f) r += 360f
    return r
}

fun cardinalZh(deg: Float): String {
    val d = ((deg % 360f) + 360f) % 360f
    val dirs = arrayOf("北", "东北", "东", "东南", "南", "西南", "西", "西北")
    return dirs[((d + 22.5f) / 45f).toInt() % 8]
}

fun formatHeading(deg: Float): String {
    val d = ((deg % 360f) + 360f) % 360f
    return "${d.roundToInt()}° ${cardinalZh(d)}"
}
