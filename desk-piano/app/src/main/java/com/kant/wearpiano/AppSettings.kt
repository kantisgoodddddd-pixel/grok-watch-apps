package com.kant.wearpiano

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kant.wearpiano.sensor.TapDetector

/** Observable, persisted settings. */
class AppSettings(context: Context) {
    private val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE).also { migrate(it) }

    /** v2 (2026-11-09): "every tap plays" defaults + louder sound; overrides the v1 values. */
    private fun migrate(sp: android.content.SharedPreferences) {
        val v = sp.getInt("schema", 1)
        if (v < 2) {
            sp.edit().putInt("schema", 2)
                .putInt("sens", 10).putInt("debounce", 55).putBoolean("quiet", false)
                .putFloat("base", TapDetector.DEFAULT_BASE_THRESHOLD.toFloat())
                .putInt("volume", MAX_VOLUME).putBoolean("maxMedia", true)
                .apply()
        }
        if (v < 3) {
            // v3: one note per tap (hysteresis detector) — reset detector settings, keep the rest
            sp.edit().putInt("schema", 3)
                .putInt("sens", TapDetector.DEFAULT_SENSITIVITY)
                .putInt("debounce", TapDetector.DEFAULT_REFRACTORY_MS)
                .putBoolean("quiet", false).putBoolean("haptic", false)
                .putFloat("base", TapDetector.DEFAULT_BASE_THRESHOLD.toFloat())
                .putBoolean("calibrated", false)
                .apply()
        }
        if (v < 4) {
            // v4: bezel = system media volume, app gain fixed at max; debug log off
            sp.edit().putInt("schema", 4).putInt("debounce", TapDetector.DEFAULT_REFRACTORY_MS).putInt("volume", MAX_VOLUME).putBoolean("sensorLog", false).putBoolean("sustain", true).apply()
        }
        if (v < 5) {
            // v5: the old calibration allowed trigger levels ~0.76 → arm motion played notes. Reset.
            sp.edit().putInt("schema", 5).putInt("sens", TapDetector.DEFAULT_SENSITIVITY)
                .putFloat("base", TapDetector.DEFAULT_BASE_THRESHOLD.toFloat())
                .putBoolean("calibrated", false).apply()
        }
    }

    private fun int(key: String, def: Int) = mutableIntStateOf(p.getInt(key, def))
    private fun bool(key: String, def: Boolean) = mutableStateOf(p.getBoolean(key, def))

    private val _volume = int("volume", MAX_VOLUME)
    var volume: Int get() = _volume.intValue; set(v) { _volume.intValue = v.coerceIn(0, MAX_VOLUME); p.edit().putInt("volume", _volume.intValue).apply() }

    private val _sens = int("sens", TapDetector.DEFAULT_SENSITIVITY)
    var sensitivity: Int get() = _sens.intValue; set(v) { _sens.intValue = v.coerceIn(1, 10); p.edit().putInt("sens", _sens.intValue).apply() }

    private val _debounce = int("debounce", TapDetector.DEFAULT_REFRACTORY_MS)
    var debounceMs: Int get() = _debounce.intValue; set(v) { _debounce.intValue = v.coerceIn(80, 300); p.edit().putInt("debounce", _debounce.intValue).apply() }

    private val _base = mutableDoubleStateOf(p.getFloat("base", TapDetector.DEFAULT_BASE_THRESHOLD.toFloat()).toDouble())
    var baseThreshold: Double get() = _base.doubleValue; set(v) { _base.doubleValue = v; p.edit().putFloat("base", v.toFloat()).apply() }

    private val _calibrated = bool("calibrated", false)
    var calibrated: Boolean get() = _calibrated.value; set(v) { _calibrated.value = v; p.edit().putBoolean("calibrated", v).apply() }

    private val _quiet = bool("quiet", false)
    var quietGate: Boolean get() = _quiet.value; set(v) { _quiet.value = v; p.edit().putBoolean("quiet", v).apply() }

    private val _velocity = bool("velocity", true)
    var velocitySensing: Boolean get() = _velocity.value; set(v) { _velocity.value = v; p.edit().putBoolean("velocity", v).apply() }

    /** Raise the system media volume to max when the app opens. */
    private val _maxMedia = bool("maxMedia", true)
    var maxMediaOnStart: Boolean get() = _maxMedia.value; set(v) { _maxMedia.value = v; p.edit().putBoolean("maxMedia", v).apply() }

    /** Debug: write every raw accelerometer sample to a CSV in filesDir/sensorlogs. */
    private val _sensorLog = bool("sensorLog", false)
    var sensorLog: Boolean get() = _sensorLog.value; set(v) { _sensorLog.value = v; p.edit().putBoolean("sensorLog", v).apply() }

    private val _haptic = bool("haptic", false)
    var haptic: Boolean get() = _haptic.value; set(v) { _haptic.value = v; p.edit().putBoolean("haptic", v).apply() }

    private val _sustain = bool("sustain", true)
    var sustain: Boolean get() = _sustain.value; set(v) { _sustain.value = v; p.edit().putBoolean("sustain", v).apply() }

    private val _transpose = int("transpose", 0)
    var transpose: Int get() = _transpose.intValue; set(v) { _transpose.intValue = v.coerceIn(-12, 12); p.edit().putInt("transpose", _transpose.intValue).apply() }

    private val _metro = bool("metro", false)
    var metronome: Boolean get() = _metro.value; set(v) { _metro.value = v; p.edit().putBoolean("metro", v).apply() }

    /** 0 = 声音 sound, 1 = 震动 haptic (EFFECT_TICK), 2 = both */
    private val _metroMode = int("metroMode", 1)
    var metronomeMode: Int get() = _metroMode.intValue; set(v) { _metroMode.intValue = v.coerceIn(0, 2); p.edit().putInt("metroMode", _metroMode.intValue).apply() }

    private val _bpm = int("bpm", 90)
    var bpm: Int get() = _bpm.intValue; set(v) { _bpm.intValue = v.coerceIn(40, 200); p.edit().putInt("bpm", _bpm.intValue).apply() }

    private val _song = mutableStateOf(p.getString("song", "ode") ?: "ode")
    var songId: String get() = _song.value; set(v) { _song.value = v; p.edit().putString("song", v).apply() }

    fun detectorConfig() = TapDetector.Config(
        baseThreshold = baseThreshold, sensitivity = sensitivity, debounceMs = debounceMs, quietGate = quietGate,
    )

    companion object { const val MAX_VOLUME = 20 }
}
