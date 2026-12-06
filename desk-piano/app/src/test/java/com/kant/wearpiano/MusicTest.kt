package com.kant.wearpiano

import com.kant.wearpiano.audio.PianoSynth
import com.kant.wearpiano.music.Notes
import com.kant.wearpiano.music.RhythmScorer
import com.kant.wearpiano.music.Songs
import com.kant.wearpiano.rec.NoteEvent
import com.kant.wearpiano.rec.Recording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicTest {
    @Test fun noteNames() {
        assertEquals(60, Notes.parse("C4"))
        assertEquals(69, Notes.parse("A4"))
        assertEquals(63, Notes.parse("D#4"))
        assertEquals(63, Notes.parse("Eb4"))
        assertEquals("C4", Notes.name(60)); assertEquals("G#4", Notes.name(68)); assertEquals("C2", Notes.name(36))
        assertTrue(Notes.isBlack(61)); assertTrue(!Notes.isBlack(64))
        assertEquals(440.0, Notes.frequency(69), 1e-9)
    }

    @Test fun songsAreValidAndPlayable() {
        assertTrue(Songs.all.size >= 20)
        for (s in Songs.all) assertTrue(s.id, s.category in Songs.categories)
        for (id in listOf("turkish", "croatian", "canon", "moonlight", "entertainer", "butterfly", "laputa")) assertTrue(id, Songs.all.any { it.id == id })
        val ids = Songs.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (s in Songs.all) {
            assertTrue(s.title, s.notes.size >= 10)
            assertTrue(s.title, s.lowest >= 36 && s.highest <= 96)
            assertTrue(s.title, s.notes.all { it.beats > 0 })
        }
        // spot checks of the melodies
        assertEquals(listOf("E4", "E4", "F4", "G4"), Songs.byId("ode").notes.take(4).map { Notes.name(it.midi) })
        assertEquals(listOf("C4", "C4", "G4", "G4", "A4", "A4", "G4"), Songs.byId("twinkle").notes.take(7).map { Notes.name(it.midi) })
        assertEquals(listOf("E5", "D#5", "E5", "D#5", "E5", "B4", "D5", "C5", "A4"), Songs.byId("elise").notes.take(9).map { Notes.name(it.midi) })
        // Ode to Joy has 4 phrases of 4 bars × 4 beats
        assertEquals(64.0, Songs.byId("ode").totalBeats, 1e-9)
        assertEquals(48.0, Songs.byId("twinkle").totalBeats, 1e-9)
    }

    @Test fun rhythmPerfectWhenSteady() {
        val r = RhythmScorer()
        val song = Songs.byId("ode")
        var t = 0L
        for (n in song.notes) { r.onTap(t, n.beats); t += (n.beats * 500).toLong() }
        assertEquals(100, r.score); assertEquals(120, r.bpm)
    }

    @Test fun rhythmPenalisesUnevenTaps() {
        val steady = RhythmScorer(); val sloppy = RhythmScorer()
        var t1 = 0L; var t2 = 0L
        for (i in 0 until 20) {
            steady.onTap(t1, 1.0); t1 += 500
            sloppy.onTap(t2, 1.0); t2 += if (i % 2 == 0) 350 else 650
        }
        assertTrue(steady.score > sloppy.score + 30)
        assertTrue(RhythmScorer.grade(95).startsWith("完美"))
    }

    @Test fun rhythmIgnoresLongPauses() {
        val r = RhythmScorer()
        var t = 0L
        repeat(6) { r.onTap(t, 1.0); t += 500 }
        t += 10_000 // user stops, then continues
        repeat(6) { r.onTap(t, 1.0); t += 500 }
        assertEquals(100, r.score)
    }

    @Test fun recordingRoundTrip() {
        val r = Recording("rec_1", "欢乐颂", 1234, listOf(NoteEvent(0, 64, 0.8f), NoteEvent(520, 65, 0.5f)))
        val back = Recording.decode("rec_1", r.encode())
        assertEquals("欢乐颂", back.title); assertEquals(1234, back.createdAt)
        assertEquals(2, back.events.size); assertEquals(65, back.events[1].midi); assertEquals(0.5f, back.events[1].velocity, 1e-3f)
        assertEquals(520, back.durationMs)
    }

    @Test fun synthProducesValidWav() {
        val pcm = PianoSynth.render(60)
        assertEquals((PianoSynth.durationFor(60) * PianoSynth.SAMPLE_RATE).toInt(), pcm.size)
        val peak = pcm.maxOf { kotlin.math.abs(it.toInt()) }
        assertTrue("peak=$peak", peak in 21000..24000)   // −3 dBFS, no saturation
        // decays: last 10% much quieter than first 10%
        val n = pcm.size / 10
        val head = pcm.take(n).sumOf { kotlin.math.abs(it.toInt()).toLong() }
        val tail = pcm.takeLast(n).sumOf { kotlin.math.abs(it.toInt()).toLong() }
        assertTrue("head=$head tail=$tail", tail * 8 < head)
        val wav = PianoSynth.wav(pcm)
        assertEquals(44 + pcm.size * 2, wav.size)
        assertEquals("RIFF", String(wav, 0, 4)); assertEquals("WAVE", String(wav, 8, 4))
    }
}
