package com.kant.wearpiano.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Low-latency software mixer on one AudioTrack (PERFORMANCE_MODE_LOW_LATENCY, smallest buffer).
 * All samples are decoded into memory once; [play] only writes a few numbers into a
 * preallocated voice slot (no allocation, no I/O, no thread hop) and can be called straight
 * from the sensor thread. A dedicated URGENT_AUDIO thread mixes ≤ [MAX_ACTIVE] sustaining
 * voices (+ fading ones) — notes overlap like a piano with pedal; when a 5th note starts,
 * the oldest one fades out over ~80 ms instead of being cut.
 */
class MixerEngine(private val context: Context) : SoundOutput {
    companion object {
        const val LOW = 36
        const val HIGH = 96
        const val MAX_ACTIVE = 3
        private const val SLOTS = 8
        private const val VERSION = "v4-clean"
        private const val TAG = "PIANO_AUDIO"
        var USAGE = AudioAttributes.USAGE_MEDIA
    }

    private val samples = arrayOfNulls<ShortArray>(HIGH - LOW + 3)   // + click hi/lo
    private val clickHi = HIGH - LOW + 1
    private val clickLo = HIGH - LOW + 2
    private val srcRate = PianoSynth.SAMPLE_RATE

    // voice slots — guarded by [lock]
    private val lock = Any()
    private val vSample = IntArray(SLOTS) { -1 }
    private val vPos = DoubleArray(SLOTS)
    private val vStep = DoubleArray(SLOTS)
    private val vGain = FloatArray(SLOTS)
    private val vFade = FloatArray(SLOTS)      // per-output-frame gain decrement (0 = sustaining)
    private val vId = IntArray(SLOTS)
    private val vEventNs = LongArray(SLOTS)    // input (sensor) timestamp, for latency stats
    private val vPlayNs = LongArray(SLOTS)
    private val vActive = BooleanArray(SLOTS)  // counts toward MAX_ACTIVE (not fading)
    private var nextId = 1

    @Volatile override var ready = false
        private set
    @Volatile override var masterVolume = 1.0f

    private var track: AudioTrack? = null
    private var outRate = 48000
    private var burst = 192
    @Volatile private var running = false

    /** Latency stats (ms) of the most recent note: input event → play() call, → first mixed block,
     *  plus the AudioTrack buffer (≈ output latency floor). */
    @Volatile var lastInToPlayMs = 0f; private set
    @Volatile var lastInToMixMs = 0f; private set
    @Volatile var bufferMs = 0f; private set
    val underruns: Int get() = runCatching { track?.underrunCount ?: 0 }.getOrDefault(0)

    override fun stats() = "audio=mixer in->play=${lastInToPlayMs}ms in->mix=${lastInToMixMs}ms buf=${bufferMs}ms underruns=$underruns"

    suspend fun init(onProgress: (Float) -> Unit = {}) {
        val dir = File(context.filesDir, "samples_$VERSION").apply { mkdirs() }
        val notes = (LOW..HIGH).toList()
        var done = 0
        withContext(Dispatchers.Default) {
            coroutineScope {
                notes.map { m ->
                    async {
                        val f = File(dir, "n$m.wav")
                        val pcm: ShortArray
                        if (!f.exists() || f.length() < 1000) {
                            pcm = PianoSynth.render(m)
                            val tmp = File(dir, "n$m.tmp"); tmp.writeBytes(PianoSynth.wav(pcm)); tmp.renameTo(f)
                        } else pcm = readWav(f)
                        samples[m - LOW] = pcm
                        synchronized(this@MixerEngine) { done++; onProgress(done * 0.95f / notes.size) }
                    }
                }.awaitAll()
            }
            samples[clickHi] = PianoSynth.click(true)
            samples[clickLo] = PianoSynth.click(false)
            startTrack()
        }
        onProgress(1f)
        ready = true
    }

    private fun readWav(f: File): ShortArray {
        val b = f.readBytes()
        val out = ShortArray((b.size - 44) / 2)
        java.nio.ByteBuffer.wrap(b, 44, out.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(out)
        return out
    }

    /** Debug overrides (intent extras) to compare output paths on a device. */
    @Volatile var usageOverride = -1
    @Volatile var perfOverride = -1

    private fun startTrack() {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        outRate = am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 48000
        burst = am.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull()?.coerceIn(64, 2048) ?: 192
        val minBytes = AudioTrack.getMinBufferSize(outRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val minFrames = minBytes / 2
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(if (usageOverride >= 0) usageOverride else USAGE).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(outRate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setPerformanceMode(if (perfOverride >= 0) perfOverride else AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setBufferSizeInBytes(maxOf(minBytes * 2, burst * 8 * 2))   // capacity for self-tuning
            .build()
        // Watch6 Classic: no FastMixer, server mixer period 1920 frames (40 ms). A 960-frame buffer
        // under-ran (crackle); the device's min size (≈160 ms) is safe but slow. Start at half the
        // min size (≈80 ms = 2 mixer periods) and grow automatically on any underrun.
        runCatching { t.setBufferSizeInFrames(maxOf(minFrames / 2, burst * 4)) }
        minFramesSafe = minFrames
        bufferMs = t.bufferSizeInFrames * 1000f / outRate
        Log.i(TAG, "AudioTrack rate=$outRate burst=$burst minFrames=$minFrames capacity=${t.bufferCapacityInFrames} buffer=${t.bufferSizeInFrames} frames (${"%.1f".format(bufferMs)} ms) perfMode=${t.performanceMode} usage=${if (usageOverride >= 0) usageOverride else USAGE} latencyHint=${runCatching { AudioTrack::class.java.getMethod("getLatency").invoke(t) }.getOrNull()}")
        track = t
        t.play()
        running = true
        Thread({ mixLoop(t) }, "piano-mixer").apply { isDaemon = true; start() }
    }

    private var minFramesSafe = 0

    private fun mixLoop(t: AudioTrack) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        var lastUnderruns = 0
        var blocks = 0
        val n = burst
        val mix = FloatArray(n)
        val out = ShortArray(n)
        while (running) {
            java.util.Arrays.fill(mix, 0f)
            synchronized(lock) {
                val mv = masterVolume
                for (v in 0 until SLOTS) {
                    val si = vSample[v]
                    if (si < 0) continue
                    val pcm = samples[si] ?: run { vSample[v] = -1; null } ?: continue
                    if (vEventNs[v] != 0L) {   // first block of this voice → latency stat
                        val now = SystemClock.elapsedRealtimeNanos()
                        lastInToMixMs = (now - vEventNs[v]) / 1e6f
                        lastInToPlayMs = (vPlayNs[v] - vEventNs[v]) / 1e6f
                        vEventNs[v] = 0L
                    }
                    var pos = vPos[v]; val step = vStep[v]; var g = vGain[v]; val fade = vFade[v]
                    val last = pcm.size - 1
                    var i = 0
                    while (i < n) {
                        val ip = pos.toInt()
                        if (ip >= last || g <= 0f) { vSample[v] = -1; vActive[v] = false; break }
                        val fr = (pos - ip).toFloat()
                        val s = pcm[ip] + (pcm[ip + 1] - pcm[ip]) * fr
                        mix[i] += s * g * mv
                        pos += step
                        if (fade > 0f) g -= fade
                        i++
                    }
                    vPos[v] = pos; vGain[v] = g
                }
            }
            for (i in 0 until n) {
                // no limiter/saturation: voices are −3 dBFS and ≤ 3 overlap with decaying tails;
                // clamp only as a safety net against int16 wrap-around
                val v = mix[i]
                out[i] = (if (v > 32767f) 32767f else if (v < -32767f) -32767f else v).toInt().toShort()
            }
            // self-tuning buffer: grow by 50 % on any new underrun (checked every ~0.5 s)
            if (++blocks % 50 == 0) {
                val u = t.underrunCount
                if (u > lastUnderruns) {
                    lastUnderruns = u
                    val cur = t.bufferSizeInFrames
                    val next = minOf((cur * 3) / 2, t.bufferCapacityInFrames)
                    if (next > cur) {
                        t.setBufferSizeInFrames(next)
                        bufferMs = t.bufferSizeInFrames * 1000f / outRate
                        Log.w(TAG, "underrun #$u → buffer $cur → ${t.bufferSizeInFrames} frames")
                    }
                }
            }
            var off = 0
            while (off < n && running) {
                val w = t.write(out, off, n - off)   // blocking
                if (w <= 0) break
                off += w
            }
        }
    }

    private fun startVoice(sampleIdx: Int, gain: Float, rate: Double, eventNs: Long, counts: Boolean): Int = synchronized(lock) {
        // keep at most MAX_ACTIVE sustaining voices: fade the oldest (~80 ms) instead of cutting it
        if (counts) {
            var active = 0; var oldest = -1
            for (v in 0 until SLOTS) if (vSample[v] >= 0 && vActive[v]) {
                active++
                if (oldest < 0 || vId[v] < vId[oldest]) oldest = v
            }
            if (active >= MAX_ACTIVE && oldest >= 0) { vActive[oldest] = false; vFade[oldest] = vGain[oldest] / (0.010f * outRate) }
        }
        var slot = -1
        for (v in 0 until SLOTS) if (vSample[v] < 0) { slot = v; break }
        if (slot < 0) {   // all busy (many fading) → reuse the quietest
            slot = 0
            for (v in 1 until SLOTS) if (vGain[v] < vGain[slot]) slot = v
        }
        val id = nextId++
        vSample[slot] = sampleIdx; vPos[slot] = 0.0; vStep[slot] = rate * srcRate / outRate
        vGain[slot] = gain; vFade[slot] = 0f; vId[slot] = id; vActive[slot] = counts
        vEventNs[slot] = if (eventNs > 0) eventNs else SystemClock.elapsedRealtimeNanos()
        vPlayNs[slot] = SystemClock.elapsedRealtimeNanos()
        id
    }

    override fun play(midi: Int, velocity: Float): Int = playAt(midi, velocity, 0L)

    /** [eventNs] = elapsedRealtimeNanos of the input (sensor event timestamp) for latency stats. */
    override fun playAt(midi: Int, velocity: Float, eventNs: Long): Int {
        if (!ready) return 0
        val m = midi.coerceIn(LOW, HIGH)
        val rate = Math.pow(2.0, (midi - m) / 12.0)
        val g = 0.85f * (0.8f + 0.2f * velocity.coerceIn(0f, 1f))
        return startVoice(m - LOW, g, rate, eventNs, true)
    }

    override fun damp(voice: Int) {
        if (voice == 0) return
        synchronized(lock) {
            for (v in 0 until SLOTS) if (vId[v] == voice && vSample[v] >= 0) { vActive[v] = false; vFade[v] = vGain[v] / (0.09f * outRate) }
        }
    }

    override fun click(accent: Boolean) {
        if (!ready) return
        startVoice(if (accent) clickHi else clickLo, 0.9f, 1.0, 0L, false)
    }

    override fun release() {
        running = false
        runCatching { track?.stop(); track?.release() }
        track = null
    }
}
