package com.kant.wearpiano.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.pow

/** Low-latency playback of the synthesized piano samples via SoundPool. */
class PianoEngine(private val context: Context) : SoundOutput {
    companion object {
        const val LOW = 36   // C2
        const val HIGH = 96  // C7
        const val MAX_VOICES = 3
        private const val VERSION = "v4-clean"   // same clean samples/dir as MixerEngine
    }

    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(MAX_VOICES)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)   // → STREAM_MUSIC, follows media volume
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        ).build()

    private val ids = IntArray(HIGH - LOW + 1)
    private var clickHi = 0
    private var clickLo = 0
    @Volatile override var ready = false
        private set
    private val damper = android.os.Handler(android.os.Looper.getMainLooper())

    /** Master volume 0..1. */
    @Volatile override var masterVolume = 1.0f

    @Volatile var lastInToPlayMs = 0f; private set
    @Volatile var plays = 0; private set

    suspend fun init(onProgress: (Float) -> Unit = {}) {
        // drop caches of older (loud / saturated) tones
        context.filesDir.listFiles()?.filter { it.name.startsWith("samples_") && it.name != "samples_$VERSION" }
            ?.forEach { it.deleteRecursively() }
        val dir = File(context.filesDir, "samples_$VERSION").apply { mkdirs() }
        val notes = (LOW..HIGH).toList()
        var done = 0
        withContext(Dispatchers.Default) {
            coroutineScope {
                notes.map { m ->
                    async {
                        val f = File(dir, "n$m.wav")
                        if (!f.exists() || f.length() < 1000) {
                            val tmp = File(dir, "n$m.tmp")
                            tmp.writeBytes(PianoSynth.wav(PianoSynth.render(m)))
                            tmp.renameTo(f)
                        }
                        synchronized(this@PianoEngine) { done++; onProgress(done * 0.7f / notes.size) }
                    }
                }.awaitAll()
            }
            val hi = File(dir, "click_hi.wav").apply { if (!exists()) writeBytes(PianoSynth.wav(PianoSynth.click(true))) }
            val lo = File(dir, "click_lo.wav").apply { if (!exists()) writeBytes(PianoSynth.wav(PianoSynth.click(false))) }

            val total = notes.size + 2
            var loaded = 0
            val all = CompletableDeferred<Unit>()
            pool.setOnLoadCompleteListener { _, _, _ ->
                loaded++
                onProgress(0.7f + 0.3f * loaded / total)
                if (loaded >= total) all.complete(Unit)
            }
            for (m in notes) ids[m - LOW] = pool.load(File(dir, "n$m.wav").path, 1)
            clickHi = pool.load(hi.path, 1)
            clickLo = pool.load(lo.path, 1)
            all.await()
        }
        ready = true
    }

    /** Play [midi] with [velocity] 0..1. Notes outside the sample range are pitch-shifted. Thread-safe. */
    override fun play(midi: Int, velocity: Float): Int {
        if (!ready) return 0
        val m = midi.coerceIn(LOW, HIGH)
        val rate = 2.0.pow((midi - m) / 12.0).toFloat().coerceIn(0.5f, 2.0f)
        // velocity only shapes loudness gently: 0 → 75 %, 1 → 100 % (soft taps stay loud)
        // samples peak at -3 dBFS; 0.7 gain leaves headroom so 3 overlapping voices don't clip
        val v = (masterVolume * 0.7f * (0.8f + 0.2f * velocity.coerceIn(0f, 1f))).coerceIn(0f, 1f)
        val id = pool.play(ids[m - LOW], v, v, 1, 0, rate)
        plays++
        return id
    }

    override fun playAt(midi: Int, velocity: Float, eventNs: Long): Int {
        val id = play(midi, velocity)
        lastInToPlayMs = (android.os.SystemClock.elapsedRealtimeNanos() - eventNs) / 1e6f
        return id
    }

    override fun stats() = "audio=soundpool in->play=${lastInToPlayMs}ms plays=$plays"

    /** Fade a voice out over ~90 ms instead of a hard (clicky) stop. */
    override fun damp(voice: Int) {
        if (voice == 0) return
        val steps = 6
        for (i in 1..steps) {
            damper.postDelayed({
                if (i == steps) pool.stop(voice)
                else { val g = masterVolume * (1f - i / steps.toFloat()) * 0.55f; pool.setVolume(voice, g, g) }
            }, i * 15L)
        }
    }

    override fun click(accent: Boolean) {
        if (!ready) return
        val v = (masterVolume * 0.9f).coerceIn(0f, 1f)
        pool.play(if (accent) clickHi else clickLo, v, v, 2, 0, 1f)
    }

    override fun release() = pool.release()
}
