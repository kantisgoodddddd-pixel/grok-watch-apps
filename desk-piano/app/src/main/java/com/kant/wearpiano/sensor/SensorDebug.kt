package com.kant.wearpiano.sensor

import android.os.SystemClock
import android.util.Log
import java.io.BufferedWriter
import java.io.File

/**
 * Sensor diagnostics (tag PIANO_SENSOR). Always: one line per detected tap and a once-per-second
 * STAT line (rate, max jerk, thresholds, sensor delivery lag, processing time per sample,
 * audio latency). Optional raw CSV (settings → 传感器日志, or `--ez sensorlog true`) in
 * filesDir/sensorlogs — `adb shell run-as com.kant.wearpiano cat files/sensorlogs/<name>.csv`.
 * Sensor thread only; no per-sample allocation unless the CSV is on.
 */
class SensorDebug(private val dir: File) {
    @Volatile var csvEnabled = false
    private var w: BufferedWriter? = null
    private val sb = StringBuilder(128)
    private var winStart = -1L
    private var n = 0
    private var maxJerk = 0.0
    private var maxLagNs = 0L
    private var procNs = 0L
    private var taps = 0
    private var t0 = -1L
    @Volatile var marks = 0
    private var lastMarks = 0
    /** Supplies audio latency numbers for the STAT line. */
    var audioStats: (() -> String)? = null

    @Synchronized fun begin() {
        winStart = -1; n = 0; maxJerk = 0.0; taps = 0; t0 = -1; lastMarks = marks; maxLagNs = 0; procNs = 0
        if (csvEnabled) runCatching {
            dir.mkdirs()
            val f = File(dir, "sensor_${System.currentTimeMillis()}.csv")
            w = f.bufferedWriter().also { it.write("t_ms,x,y,z,jerk,thr_on,noise,armed,event,lag_ms\n") }
            Log.i(TAG, "CSV log → ${f.absolutePath}")
        }
    }

    @Synchronized fun end() { runCatching { w?.close() }; w = null }

    /** [procStartNs] = System.nanoTime() when the sample callback started. */
    fun onSample(t: Long, x: Double, y: Double, z: Double, d: TapDetector, tap: TapDetector.Tap?, procStartNs: Long) {
        val now = SystemClock.elapsedRealtimeNanos()
        if (t0 < 0) t0 = t
        if (winStart < 0) winStart = t
        n++
        val j = d.lastJerk
        if (j > maxJerk) maxJerk = j
        val lag = now - t
        if (lag > maxLagNs) maxLagNs = lag
        if (tap != null) {
            taps++
            Log.i(TAG, "TAP t=${(tap.timeNs - t0) / 1_000_000} peak=${r2(tap.magnitude)} thrOn=${r2(d.thrOn)} noise=${r2(d.noiseFloor)} hum=${r2(d.humLevel)} lag=${lag / 1_000_000}ms")
        }
        if (w != null) writeCsv(t, x, y, z, j, d, tap, lag)
        procNs += System.nanoTime() - procStartNs
        if (t - winStart >= 1_000_000_000L) {
            Log.i(TAG, "STAT rate=${n}Hz maxJerk=${r2(maxJerk)} noise=${r2(d.noiseFloor)} thrOn=${r2(d.thrOn)} hum=${r2(d.humLevel)} " +
                "taps=$taps maxLag=${maxLagNs / 1_000_000}ms proc=${procNs / 1000 / maxOf(n, 1)}us/sample ${audioStats?.invoke() ?: ""}")
            winStart = t; n = 0; maxJerk = 0.0; taps = 0; maxLagNs = 0; procNs = 0
        }
    }

    @Synchronized private fun writeCsv(t: Long, x: Double, y: Double, z: Double, j: Double, d: TapDetector, tap: TapDetector.Tap?, lag: Long) {
        val out = w ?: return
        val m = marks
        val ev = when { tap != null -> "TAP"; m != lastMarks -> "NOTE"; else -> "" }
        lastMarks = m
        sb.setLength(0)
        sb.append((t - t0) / 1_000_000).append(',').append(x.toFloat()).append(',').append(y.toFloat()).append(',').append(z.toFloat())
            .append(',').append(j.toFloat()).append(',').append(d.thrOn.toFloat()).append(',').append(d.noiseFloor.toFloat())
            .append(',').append(if (d.isArmed) 1 else 0).append(',').append(ev).append(',').append(lag / 1_000_000).append('\n')
        try { out.append(sb) } catch (e: java.io.IOException) { w = null }
    }

    private fun r2(v: Double) = Math.round(v * 100) / 100.0

    companion object { const val TAG = "PIANO_SENSOR" }
}
