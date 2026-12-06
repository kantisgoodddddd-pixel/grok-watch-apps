package com.kant.wearpiano.sensor

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Detects finger taps on a desk (transmitted through the wrist) from raw accelerometer samples.
 * Pure Kotlin, allocation-free per sample (except the returned [Tap]).
 *
 * Goal: exactly ONE event per physical tap, never one from our own sound.
 *
 * Measured on a Galaxy Watch6 Classic (100 Hz): resting wrist jerk ≈ 0.05–0.3, light tap 1.8–2.1,
 * normal/hard tap 3–13, and — the cause of the v2 note storm — the watch's own speaker playing
 * a note at full volume shakes the accelerometer with jerk peaks up to ~1.7 for the whole note,
 * mostly on ONE axis (x ≈ 1.4, z ≈ 0.9, y ≈ 0.4).
 *
 * Per sample:
 *  1. 1st-order IIR high-pass (gravity / arm swing), per-axis jerk dᵢ = |Δ filtered|.
 *  2. Own-sound subtraction: while a note we played is sounding, subtract margin × the
 *     learned per-axis speaker vibration hᵢ from |dᵢ| (hᵢ is re-measured after every note).
 *  3. Envelope (12 ms decay) of the remaining jerk; adaptive noise floor (external vibration).
 *  4. Fire on a RISING edge through thrOn when armed and outside the refractory period;
 *     re-arm only after the envelope stayed below thrOff for [Config.rearmMs] (hysteresis).
 *  5. A short blank right at each note start (speaker attack transient).
 * All own-note times are absolute (elapsedRealtimeNanos = SensorEvent.timestamp base), so a
 * late-delivered sensor batch is still aligned with the sound.
 */
class TapDetector(config: Config = Config()) {

    data class Config(
        val baseThreshold: Double = DEFAULT_BASE_THRESHOLD,
        /** 1 (least sensitive) .. 10 (most sensitive); scales [baseThreshold] ×2 .. ×0.5. */
        val sensitivity: Int = DEFAULT_SENSITIVITY,
        /** Refractory period: minimum time between two taps. */
        val debounceMs: Int = DEFAULT_REFRACTORY_MS,
        /** Optional: ignore shocks while the arm is moving (off by default). */
        val quietGate: Boolean = false,
        val rearmMs: Int = 40,
        val rearmRatio: Double = 0.4,
        val noiseFactor: Double = 4.0,
        val noiseTauMs: Double = 600.0,
        /** Blank right after each note start (speaker attack). */
        val blankMs: Int = 60,
        /** Own-sound subtraction: margin × learned per-axis hum. */
        val humMargin: Double = 1.1,
        /** While our sound plays the (hum-subtracted) threshold is scaled by this. */
        val humThrScale: Double = 1.0,
        /** Starting hum guess (x, y, z) — measured on Kant's Watch6 Classic at full volume. */
        val humInitX: Double = 1.4, val humInitY: Double = 0.45, val humInitZ: Double = 0.9,
        val maxDisarmMs: Int = 250,
        /** 0 = fire on the crossing sample itself (lowest latency; velocity from that sample). */
        val peakSamples: Int = 0,
        val hpCutoffHz: Double = 15.0,
        val warmupMs: Int = 300,
        /** Absolute floor for the trigger level: wrist/arm motion on the Watch6 reaches ~0.8–1.0,
         *  real light taps ~1.8+, so never trigger below this regardless of sensitivity/calibration. */
        val minThreshold: Double = 1.1,
    )

    data class Tap(val timeNs: Long, val magnitude: Double, val strength: Double)

    @Volatile var config: Config = config

    private var px = 0.0; private var py = 0.0; private var pz = 0.0
    private var hx = 0.0; private var hy = 0.0; private var hz = 0.0
    private var lastNs = -1L
    private var startNs = -1L
    private var lastTapNs = Long.MIN_VALUE / 2
    private var suppressUntilNs = Long.MIN_VALUE
    private var env = 0.0
    private var prevEnv = 0.0
    private var armed = true
    private var belowSinceNs = -1L
    private var belowOnSinceNs = -1L
    private var lx = 0.0; private var ly = 0.0; private var lz = 0.0
    private var motion = 0.0
    private var pendingNs = -1L
    private var pendingPeak = 0.0
    private var pendingLeft = 0
    private var pendingThr = 1.0

    // own notes (written from any thread, read on the sensor thread)
    @Volatile private var noteStartNs = NEVER
    @Volatile private var noteEndNs = NEVER
    private var seenNoteStart = NEVER
    private var measStartNs = 0L
    private var measEndNs = 0L
    private var mX = 0.0; private var mY = 0.0; private var mZ = 0.0
    private var measValid = false
    private var humX = config.humInitX; private var humY = config.humInitY; private var humZ = config.humInitZ

    @Volatile var lastJerk: Double = 0.0; private set
    @Volatile var noiseFloor: Double = 0.0; private set
    @Volatile var thrOn: Double = 1.0; private set
    val humLevel: Double get() = sqrt(humX * humX + humY * humY + humZ * humZ)
    val isArmed: Boolean get() = armed

    val threshold: Double get() = thresholdFor(config.baseThreshold, config.sensitivity)

    fun reset() {
        lastNs = -1; startNs = -1; lastTapNs = Long.MIN_VALUE / 2; lastJerk = 0.0
        env = 0.0; prevEnv = 0.0; armed = true; belowSinceNs = -1; belowOnSinceNs = -1; motion = 0.0
        noiseFloor = 0.0; pendingNs = -1; suppressUntilNs = Long.MIN_VALUE
        measValid = false
        noteStartNs = NEVER; noteEndNs = NEVER; seenNoteStart = NEVER
    }

    fun suppressUntil(untilNs: Long) { suppressUntilNs = maxOf(suppressUntilNs, untilNs) }

    /** Thread-safe: the app started a sound at [startNs] (elapsedRealtimeNanos) lasting ~[durationMs]. */
    fun onOwnNote(startNs: Long, durationMs: Int) {
        val end = startNs + durationMs * 1_000_000L
        if (end > noteEndNs) noteEndNs = end
        noteStartNs = startNs
    }

    /** Thread-safe: ignore [ms] from [startNs] (e.g. our own haptic tick / metronome click). */
    fun blankAt(startNs: Long, ms: Int) { pendingBlankEnd = startNs + ms * 1_000_000L }
    @Volatile private var pendingBlankEnd = NEVER

    fun onSample(timeNs: Long, x: Double, y: Double, z: Double): Tap? {
        val c = config
        if (lastNs < 0) {
            px = x; py = y; pz = z; hx = 0.0; hy = 0.0; hz = 0.0
            lastNs = timeNs; startNs = timeNs
            lx = x; ly = y; lz = z
            return null
        }
        val dt = ((timeNs - lastNs) / 1e9).coerceIn(0.0005, 0.1)
        lastNs = timeNs

        // new own note → blank its attack, start a hum measurement window
        val ns = noteStartNs
        if (ns != seenNoteStart) {
            seenNoteStart = ns
            suppressUntil(ns + c.blankMs * 1_000_000L)
            measStartNs = ns + 150_000_000L; measEndNs = ns + 650_000_000L
            mX = 0.0; mY = 0.0; mZ = 0.0; measValid = true
        }
        val pbe = pendingBlankEnd
        if (pbe > suppressUntilNs) suppressUntil(pbe)

        val rc = 1.0 / (2 * Math.PI * c.hpCutoffHz)
        val a = rc / (rc + dt)
        val nhx = a * (hx + x - px); val nhy = a * (hy + y - py); val nhz = a * (hz + z - pz)
        px = x; py = y; pz = z
        val dx = abs(nhx - hx); val dy = abs(nhy - hy); val dz = abs(nhz - hz)
        hx = nhx; hy = nhy; hz = nhz

        // own-sound subtraction (full while sounding, fading over the last 300 ms)
        val shape = if (timeNs < ns) 0.0 else ((noteEndNs - timeNs) / 300e6).coerceIn(0.0, 1.0)
        val k = c.humMargin * shape
        val ex = maxOf(0.0, dx - k * humX); val ey = maxOf(0.0, dy - k * humY); val ez = maxOf(0.0, dz - k * humZ)
        val jerk = sqrt(ex * ex + ey * ey + ez * ez)
        lastJerk = jerk

        if (measValid && timeNs >= measStartNs) {
            if (dx > mX) mX = dx; if (dy > mY) mY = dy; if (dz > mZ) mZ = dz
            if (timeNs >= measEndNs) {
                // capped at 1.3 × the full-volume measurement so arm motion during the window
                // can't teach the detector to go deaf; lower volume → smaller hum is learned
                humX = (0.6 * humX + 0.4 * mX).coerceIn(0.4 * c.humInitX, 1.3 * c.humInitX)
                humY = (0.6 * humY + 0.4 * mY).coerceIn(0.4 * c.humInitY, 1.3 * c.humInitY)
                humZ = (0.6 * humZ + 0.4 * mZ).coerceIn(0.4 * c.humInitZ, 1.3 * c.humInitZ)
                measValid = false
            }
        }

        prevEnv = env
        env = maxOf(jerk, env * exp(-dt / 0.012))

        val kk = dt / (1.0 + dt)
        lx += kk * (x - lx); ly += kk * (y - ly); lz += kk * (z - lz)
        val mx = x - lx; val my = y - ly; val mz = z - lz
        motion += (dt * 1000 / (250.0 + dt * 1000)) * (minOf(sqrt(mx * mx + my * my + mz * mz), 3.0) - motion)

        val sinceStartMs = (timeNs - startNs) / 1_000_000
        val sinceTapMs = (timeNs - lastTapNs) / 1_000_000
        val absThr = maxOf(threshold, c.minThreshold) * (if (shape > 0) c.humThrScale else 1.0)
        val on = maxOf(absThr, noiseFloor * c.noiseFactor)
        val off = on * c.rearmRatio
        thrOn = on

        if (sinceTapMs > 150 && shape == 0.0) {
            val tau = if (sinceStartMs < c.warmupMs) 80.0 else c.noiseTauMs
            noiseFloor += (dt * 1000 / (tau + dt * 1000)) * (minOf(env, off) - noiseFloor)
        }

        if (pendingNs >= 0) {
            if (jerk > pendingPeak) pendingPeak = jerk
            pendingLeft--
            if (pendingLeft <= 0) return emitPending()
            return null
        }

        if (env < on) { if (belowOnSinceNs < 0) belowOnSinceNs = timeNs } else belowOnSinceNs = -1
        if (!armed) {
            if (env < off) {
                if (belowSinceNs < 0) belowSinceNs = timeNs
                if ((timeNs - belowSinceNs) / 1_000_000 >= c.rearmMs) armed = true
            } else belowSinceNs = -1
            if (!armed && sinceTapMs > c.maxDisarmMs && belowOnSinceNs >= 0 &&
                (timeNs - belowOnSinceNs) / 1_000_000 >= 2 * c.rearmMs) armed = true
            if (!armed) return null
        }

        if (timeNs < suppressUntilNs) {
            if (env >= off) { armed = false; belowSinceNs = -1 }
            return null
        }
        if (sinceStartMs < c.warmupMs) return null
        if (sinceTapMs < c.debounceMs) return null
        if (env < on || prevEnv >= on) return null
        if (c.quietGate && motion > MOTION_LIMIT) return null

        lastTapNs = timeNs
        armed = false; belowSinceNs = -1
        measValid = false
        pendingNs = timeNs; pendingPeak = jerk; pendingLeft = c.peakSamples; pendingThr = on
        if (pendingLeft <= 0) return emitPending()
        return null
    }

    private fun emitPending(): Tap {
        val t = Tap(pendingNs, pendingPeak, strengthFor(pendingPeak, pendingThr))
        pendingNs = -1
        return t
    }

    companion object {
        const val MOTION_LIMIT = 0.8
        private const val NEVER = Long.MIN_VALUE / 4
        /** Absolute threshold at default sensitivity ≈ 1.5 × 0.79 ≈ 1.2. */
        const val DEFAULT_BASE_THRESHOLD = 1.5
        const val DEFAULT_SENSITIVITY = 7
        const val DEFAULT_REFRACTORY_MS = 120

        fun thresholdFor(base: Double, sensitivity: Int): Double {
            val s = sensitivity.coerceIn(1, 10)
            return base * 2.0 * (0.25).pow((s - 1) / 9.0)
        }

        fun strengthFor(mag: Double, thr: Double): Double {
            val r = (ln(mag / thr) / ln(10.0)).coerceIn(0.0, 1.0)
            return 0.15 + 0.85 * r
        }
    }
}

/**
 * Desk calibration: keep the wrist still for a moment, then tap 3 times.
 * The base threshold becomes ~35 % of the softest tap peak, but well above the noise.
 */
class TapCalibrator(private val taps: Int = 3) {
    enum class Phase { NOISE, TAPS, DONE }

    private val probe = TapDetector(
        TapDetector.Config(baseThreshold = 0.0, sensitivity = 6, debounceMs = 150, warmupMs = 200, blankMs = 0)
    )
    private var t0 = -1L
    private var noiseMax = 0.0
    private val peaks = ArrayList<Double>()

    var phase = Phase.NOISE
        private set
    val tapsDone: Int get() = peaks.size
    var result: Double? = null
        private set

    fun onSample(timeNs: Long, x: Double, y: Double, z: Double): Phase {
        if (t0 < 0) t0 = timeNs
        val elapsedMs = (timeNs - t0) / 1_000_000
        when (phase) {
            Phase.NOISE -> {
                probe.onSample(timeNs, x, y, z)
                if (elapsedMs > 250) noiseMax = maxOf(noiseMax, probe.lastJerk)
                if (elapsedMs >= NOISE_MS) {
                    val probeBase = maxOf(noiseMax * 4, MIN_PROBE) / TapDetector.thresholdFor(1.0, 6)
                    probe.config = probe.config.copy(baseThreshold = probeBase)
                    phase = Phase.TAPS
                }
            }
            Phase.TAPS -> {
                val tap = probe.onSample(timeNs, x, y, z)
                if (tap != null) {
                    peaks += tap.magnitude
                    if (peaks.size >= taps) {
                        val softest = peaks.min()
                        val target = maxOf(softest * 0.5, noiseMax * 5, MIN_TARGET)
                        result = target / TapDetector.thresholdFor(1.0, TapDetector.DEFAULT_SENSITIVITY)
                        phase = Phase.DONE
                    }
                }
            }
            Phase.DONE -> {}
        }
        return phase
    }

    companion object {
        const val NOISE_MS = 1200L
        const val MIN_PROBE = 0.6
        const val MIN_TARGET = 1.1
    }
}
