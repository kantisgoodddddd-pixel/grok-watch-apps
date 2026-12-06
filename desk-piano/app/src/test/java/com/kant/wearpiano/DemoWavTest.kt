package com.kant.wearpiano

import com.kant.wearpiano.audio.PianoSynth
import com.kant.wearpiano.music.Song
import com.kant.wearpiano.music.Songs
import org.junit.Test
import java.io.File

/**
 * Writes WAVs using the same synthesized tones as the watch (for listening on a PC):
 * dist/音色试听_欢乐颂.wav plus one preview per built-in song in dist/songs_preview/.
 * Like the watch with sustain on, notes ring on and overlap (plain sum, as on the watch).
 */
class DemoWavTest {
    private val cache = HashMap<Int, ShortArray>()

    private fun render(song: Song): ShortArray {
        val sr = PianoSynth.SAMPLE_RATE
        val msPerBeat = 60000.0 / song.bpm
        val total = ((song.totalBeats * msPerBeat / 1000 + 2.2) * sr).toInt()
        val mix = DoubleArray(total)
        var t = 0.0
        for (n in song.notes) {
            val pcm = cache.getOrPut(n.midi) { PianoSynth.render(n.midi) }
            val start = (t / 1000 * sr).toInt()
            for (i in pcm.indices) if (start + i < total) mix[start + i] += pcm[i] / 32767.0
            t += n.beats * msPerBeat
        }
        // same as the watch mixer: voice gain 0.85, plain sum, clamp only as a safety net
        return ShortArray(total) { (mix[it] * 0.85 * 32767).toInt().coerceIn(-32767, 32767).toShort() }
    }

    private val dist = File(System.getProperty("user.dir")).parentFile.resolve("dist")

    @Test fun writeDemo() {
        dist.mkdirs()
        dist.resolve("音色试听_欢乐颂.wav").writeBytes(PianoSynth.wav(render(Songs.byId("ode"))))
    }

    @Test fun writeSongPreviews() {
        val dir = dist.resolve("songs_preview").apply { mkdirs() }
        Songs.all.forEachIndexed { i, s ->
            dir.resolve("%02d_%s_%s.wav".format(i + 1, s.id, s.title.replace(Regex("[\\\\/:*?\"<>|· ]"), ""))).writeBytes(PianoSynth.wav(render(s)))
        }
    }
}
