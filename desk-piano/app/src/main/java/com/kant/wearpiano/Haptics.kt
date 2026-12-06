package com.kant.wearpiano

import android.content.Context
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator

class Haptics(context: Context) {
    @Suppress("DEPRECATION")
    private val vib: Vibrator? = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    /** Silent metronome tick on the wrist. Returns the time (elapsedRealtimeNanos) until which
     *  the accelerometer should ignore shocks caused by our own vibration. */
    fun tick(strong: Boolean = false): Long {
        val v = vib ?: return 0
        if (!v.hasVibrator()) return 0
        v.vibrate(VibrationEffect.createPredefined(if (strong) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK))
        return SystemClock.elapsedRealtimeNanos() + 60_000_000L
    }

    fun noteFeedback(): Long = tick(false)
}
