package com.kant.wearpiano.audio

import com.kant.wearpiano.music.Notes
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Generates piano-like tones with additive synthesis: slightly inharmonic partials,
 * two detuned "strings", per-partial two-stage decay and a short hammer-noise transient.
 * Everything is computed on-device (no third-party samples → no licensing issues).
 */
object PianoSynth {
    const val SAMPLE_RATE = 24000

    fun durationFor(midi: Int): Double = (2.0 - (midi - 48) * 0.015).coerceIn(1.3, 2.0)

    /**
     * Extra gain for partials in the 1–4 kHz band that a watch speaker reproduces well
     * (bell curve on a log-frequency axis, centred ~2.2 kHz).
     */
    fun presence(f: Double): Double {
        val o = ln(f / 2200.0) / ln(2.0)
        return 1.0 + 2.4 * exp(-(o * o) / (2 * 0.9 * 0.9))
    }

    /**
     * One clean piano-like tone per note (v4): additive partials with a mild 1–4 kHz presence lift
     * (watch speaker), two-stage exponential decay, 3 ms raised-cosine attack (no click),
     * 60 ms release. No saturation, no octave layer. Peak normalised to −3 dBFS.
     */
    fun render(midi: Int, sampleRate: Int = SAMPLE_RATE): ShortArray {
        val f0 = Notes.frequency(midi)
        val n = (durationFor(midi) * sampleRate).toInt()
        val out = DoubleArray(n)
        val baseDecay = 1.1 + (midi - 36).coerceAtLeast(0) * 0.05
        val inharm = 0.00012 * Math.pow(2.0, (midi - 60) / 12.0)
        for (k in 1..12) {
            val fk = k * f0 * sqrt(1 + inharm * k * k)
            if (fk > sampleRate * 0.42) break
            var amp = exp(-0.35 * (k - 1)) * (1.0 + 0.6 * (presence(fk) - 1.0))
            if (k == 2) amp *= 1.15
            if (midi < 55 && k == 1) amp *= 0.7
            val dk = baseDecay * (1 + 0.3 * (k - 1))
            for (s in 0..1) {
                val f = fk * (if (s == 0) 1.0 else 1.0007)
                val w = 2 * PI * f / sampleRate
                val ph0 = s * 0.7 * k
                var e1 = 0.55; var e2 = 0.45
                val r1 = exp(-dk / sampleRate); val r2 = exp(-dk * 0.25 / sampleRate)
                var re = cos(ph0); var im = sin(ph0)
                val cw = cos(w); val sw = sin(w)
                val a = 0.5 * amp
                for (i in 0 until n) {
                    out[i] += a * (e1 + e2) * im
                    e1 *= r1; e2 *= r2
                    val nre = re * cw - im * sw
                    im = re * sw + im * cw
                    re = nre
                }
            }
        }
        val attack = (0.003 * sampleRate).toInt()
        val release = (0.06 * sampleRate).toInt()
        for (i in 0 until n) {
            var g = 1.0
            if (i < attack) g = 0.5 - 0.5 * cos(PI * i / attack)
            if (i > n - release) g *= 0.5 + 0.5 * cos(PI * (i - (n - release)) / release)
            out[i] *= g
        }
        return normalize(out, PEAK)
    }

    /** −3 dBFS */
    const val PEAK = 0.708

    /** Short wood-block style click for the metronome. */
    fun click(accent: Boolean, sampleRate: Int = SAMPLE_RATE): ShortArray {
        val n = (0.05 * sampleRate).toInt()
        val f = if (accent) 2000.0 else 1400.0
        val out = DoubleArray(n) { i ->
            val t = i.toDouble() / sampleRate
            sin(2 * PI * f * t) * exp(-t / 0.008) + 0.4 * sin(2 * PI * f * 2.01 * t) * exp(-t / 0.004)
        }
        return normalize(out, if (accent) 0.9 else 0.7)
    }

    private fun normalize(x: DoubleArray, peak: Double): ShortArray {
        var m = 1e-9
        for (v in x) if (abs(v) > m) m = abs(v)
        val g = peak * 32767 / m
        return ShortArray(x.size) { (x[it] * g).toInt().coerceIn(-32768, 32767).toShort() }
    }

    /** 16-bit mono PCM WAV. */
    fun wav(pcm: ShortArray, sampleRate: Int = SAMPLE_RATE): ByteArray {
        val dataLen = pcm.size * 2
        val bos = ByteArrayOutputStream(44 + dataLen)
        fun i32(v: Int) { bos.write(v and 0xff); bos.write(v shr 8 and 0xff); bos.write(v shr 16 and 0xff); bos.write(v shr 24 and 0xff) }
        fun i16(v: Int) { bos.write(v and 0xff); bos.write(v shr 8 and 0xff) }
        bos.write("RIFF".toByteArray()); i32(36 + dataLen); bos.write("WAVE".toByteArray())
        bos.write("fmt ".toByteArray()); i32(16); i16(1); i16(1); i32(sampleRate); i32(sampleRate * 2); i16(2); i16(16)
        bos.write("data".toByteArray()); i32(dataLen)
        val buf = ByteArray(dataLen)
        for (i in pcm.indices) { val v = pcm[i].toInt(); buf[2 * i] = (v and 0xff).toByte(); buf[2 * i + 1] = (v shr 8 and 0xff).toByte() }
        bos.write(buf)
        return bos.toByteArray()
    }
}
