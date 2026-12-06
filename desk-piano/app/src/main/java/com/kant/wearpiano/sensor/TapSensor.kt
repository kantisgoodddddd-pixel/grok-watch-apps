package com.kant.wearpiano.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread

/** Streams raw accelerometer samples (event.timestamp in ns) on a dedicated high-priority thread. */
class TapSensor(context: Context) : SensorEventListener {
    fun interface SampleListener { fun onSample(timeNs: Long, x: Double, y: Double, z: Double) }

    private val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accel: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var thread: HandlerThread? = null
    @Volatile private var listener: SampleListener? = null

    val available: Boolean get() = accel != null

    /** [l] runs on the sensor thread — keep it fast (play sound, post UI update). */
    fun start(l: SampleListener) {
        val s = accel ?: return
        stop()
        listener = l
        val t = HandlerThread("tap-sensor", android.os.Process.THREAD_PRIORITY_URGENT_AUDIO).apply { start() }
        thread = t
        sm.registerListener(this, s, SensorManager.SENSOR_DELAY_FASTEST, Handler(t.looper))
    }

    fun stop() {
        sm.unregisterListener(this)
        thread?.quitSafely()
        thread = null
        listener = null
    }

    override fun onSensorChanged(e: SensorEvent) {
        listener?.onSample(e.timestamp, e.values[0].toDouble(), e.values[1].toDouble(), e.values[2].toDouble())
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
