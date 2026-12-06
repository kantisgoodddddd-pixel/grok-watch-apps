package com.kant.omantide

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import kotlin.math.*

data class Pin(val lat: Double, val lon: Double, val t: Long)

class PinStore(ctx: Context) {
    private val p = ctx.getSharedPreferences("pins", Context.MODE_PRIVATE)
    fun get(key: String): Pin? = if (!p.contains("${key}_lat")) null else
        Pin(p.getString("${key}_lat", "0")!!.toDouble(), p.getString("${key}_lon", "0")!!.toDouble(), p.getLong("${key}_t", 0))
    fun put(key: String, l: Location) = p.edit().putString("${key}_lat", l.latitude.toString())
        .putString("${key}_lon", l.longitude.toString()).putLong("${key}_t", System.currentTimeMillis()).apply()
}

class Gps(private val ctx: Context, private val onFix: (Location) -> Unit) : LocationListener {
    private val lm = ctx.getSystemService(LocationManager::class.java)
    @SuppressLint("MissingPermission")
    fun start() {
        try {
            for (prov in listOf(LocationManager.GPS_PROVIDER, LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                if (lm.allProviders.contains(prov)) {
                    lm.getLastKnownLocation(prov)?.let { if (System.currentTimeMillis() - it.time < 10 * 60_000) onFix(it) }
                    lm.requestLocationUpdates(prov, 2000L, 0f, this, Looper.getMainLooper())
                }
            }
        } catch (_: SecurityException) {}
    }
    fun stop() = lm.removeUpdates(this)
    override fun onLocationChanged(l: Location) = onFix(l)
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}
}

class Compass(ctx: Context, private val onAz: (Float) -> Unit) : SensorEventListener {
    private val sm = ctx.getSystemService(SensorManager::class.java)
    var declination = 0f
    private val r = FloatArray(9); private val o = FloatArray(3)
    fun start() { sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) } }
    fun stop() = sm.unregisterListener(this)
    fun setLocation(l: Location) {
        declination = GeomagneticField(l.latitude.toFloat(), l.longitude.toFloat(), l.altitude.toFloat(), System.currentTimeMillis()).declination
    }
    override fun onSensorChanged(e: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(r, e.values)
        SensorManager.getOrientation(r, o)
        onAz(((Math.toDegrees(o[0].toDouble()).toFloat() + declination) + 360f) % 360f)
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
}

fun distanceM(a: Location, p: Pin): Float { val out = FloatArray(2); Location.distanceBetween(a.latitude, a.longitude, p.lat, p.lon, out); return out[0] }
fun bearingDeg(a: Location, p: Pin): Float { val out = FloatArray(2); Location.distanceBetween(a.latitude, a.longitude, p.lat, p.lon, out); return (out[1] + 360f) % 360f }
fun cardinalZh(d: Float): String = arrayOf("北", "东北", "东", "东南", "南", "西南", "西", "西北")[(((d + 22.5f) % 360f) / 45f).toInt() % 8]
