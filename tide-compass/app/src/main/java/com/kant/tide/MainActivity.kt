package com.kant.tide

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.wear.compose.material.MaterialTheme
import com.kant.tide.data.EmbeddedTides
import com.kant.tide.data.GST
import com.kant.tide.data.SavedPoint
import com.kant.tide.data.lerpAngle
import com.kant.tide.ui.CompassUiState
import com.kant.tide.ui.TideApp
import java.time.ZonedDateTime

class MainActivity : ComponentActivity() {
    private lateinit var compass: CompassController
    private lateinit var store: PointStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        compass = CompassController(this)
        store = PointStore(this)
        val catalog = EmbeddedTides.catalog

        setContent {
            MaterialTheme {
                val locator = remember { Locator(this) }
                var parking by remember { mutableStateOf(store.get("parking")) }
                var start by remember { mutableStateOf(store.get("start")) }
                var pendingSave by remember { mutableStateOf<String?>(null) }
                var locError by remember { mutableStateOf<String?>(null) }

                val permLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions(),
                ) { granted ->
                    if (granted.values.any { it }) {
                        pendingSave?.let { id ->
                            locator.fetch { loc ->
                                if (loc == null) {
                                    locError = "无法定位"
                                } else {
                                    locError = null
                                    val point = SavedPoint(
                                        id = id,
                                        labelZh = if (id == "parking") "停车点" else "起点",
                                        lat = loc.latitude,
                                        lon = loc.longitude,
                                        savedAtMs = System.currentTimeMillis(),
                                    )
                                    store.save(point)
                                    if (id == "parking") parking = point else start = point
                                }
                                pendingSave = null
                            }
                        }
                    } else {
                        locError = "需要定位权限"
                        pendingSave = null
                    }
                }

                fun savePoint(id: String) {
                    locError = null
                    if (!locator.hasPermission()) {
                        pendingSave = id
                        permLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                        return
                    }
                    locator.fetch { loc ->
                        if (loc == null) {
                            locError = "无法定位，请到开阔处再试"
                        } else {
                            val point = SavedPoint(
                                id = id,
                                labelZh = if (id == "parking") "停车点" else "起点",
                                lat = loc.latitude,
                                lon = loc.longitude,
                                savedAtMs = System.currentTimeMillis(),
                            )
                            store.save(point)
                            if (id == "parking") parking = point else start = point
                        }
                    }
                }

                fun clearPoint(id: String) {
                    store.clear(id)
                    if (id == "parking") parking = null else start = null
                }

                val state = CompassUiState(
                    headingDeg = compass.heading,
                    accuracy = compass.accuracy,
                    myLat = locator.last?.latitude,
                    myLon = locator.last?.longitude,
                    parking = parking,
                    start = start,
                    locating = locator.locating,
                    locationError = locError,
                )
                TideApp(
                    catalog = catalog,
                    now = ZonedDateTime.now(GST),
                    compass = state,
                    onSavePoint = ::savePoint,
                    onClearPoint = ::clearPoint,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        compass.start()
    }

    override fun onPause() {
        super.onPause()
        compass.stop()
    }
}

class CompassController(context: Context) : SensorEventListener {
    private val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    var heading by mutableStateOf(0f)
        private set
    var accuracy by mutableStateOf(SensorManager.SENSOR_STATUS_UNRELIABLE)
        private set
    private var filtered = Float.NaN

    fun start() {
        val rv = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (rv != null) {
            sm.registerListener(this, rv, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        sm.unregisterListener(this)
    }

    override fun onAccuracyChanged(sensor: Sensor?, acc: Int) {
        accuracy = acc
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
        val rot = FloatArray(9)
        SensorManager.getRotationMatrixFromVector(rot, event.values)
        val orient = FloatArray(3)
        SensorManager.getOrientation(rot, orient)
        var az = Math.toDegrees(orient[0].toDouble()).toFloat()
        if (az < 0f) az += 360f
        filtered = if (filtered.isNaN()) az else lerpAngle(filtered, az, 0.18f)
        heading = filtered
    }
}

class PointStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("tide_points", Context.MODE_PRIVATE)

    fun get(id: String): SavedPoint? {
        if (!sp.contains("${id}_lat")) return null
        return SavedPoint(
            id = id,
            labelZh = sp.getString("${id}_label", id) ?: id,
            lat = Double.fromBits(sp.getLong("${id}_lat", 0L)),
            lon = Double.fromBits(sp.getLong("${id}_lon", 0L)),
            savedAtMs = sp.getLong("${id}_at", 0L),
        )
    }

    fun save(point: SavedPoint) {
        sp.edit()
            .putLong("${point.id}_lat", point.lat.toRawBits())
            .putLong("${point.id}_lon", point.lon.toRawBits())
            .putLong("${point.id}_at", point.savedAtMs)
            .putString("${point.id}_label", point.labelZh)
            .apply()
    }

    fun clear(id: String) {
        sp.edit()
            .remove("${id}_lat")
            .remove("${id}_lon")
            .remove("${id}_at")
            .remove("${id}_label")
            .apply()
    }
}

class Locator(private val context: Context) {
    private val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    var last by mutableStateOf<Location?>(null)
    var locating by mutableStateOf(false)

    fun hasPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    fun fetch(onDone: (Location?) -> Unit) {
        if (!hasPermission()) {
            onDone(null)
            return
        }
        locating = true
        last = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        ).mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }

        val executor = ContextCompat.getMainExecutor(context)
        try {
            lm.getCurrentLocation(LocationManager.GPS_PROVIDER, CancellationSignal(), executor) { loc ->
                locating = false
                if (loc != null) last = loc
                onDone(loc ?: last)
            }
        } catch (_: SecurityException) {
            locating = false
            onDone(last)
        } catch (_: Exception) {
            locating = false
            onDone(last)
        }
    }
}
