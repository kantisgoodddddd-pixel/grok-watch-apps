package com.kant.wearpiano

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kant.wearpiano.audio.MixerEngine
import com.kant.wearpiano.audio.SoundOutput
import com.kant.wearpiano.music.RhythmScorer
import com.kant.wearpiano.music.Song
import com.kant.wearpiano.music.Songs
import com.kant.wearpiano.rec.Recorder
import com.kant.wearpiano.rec.RecordingStore
import com.kant.wearpiano.sensor.TapDetector
import com.kant.wearpiano.sensor.TapSensor
import java.io.File

/** App-wide singletons and shared state. */
class PianoApp(context: Context) {
    val settings = AppSettings(context)
    val mixer = MixerEngine(context)
    val pool = com.kant.wearpiano.audio.PianoEngine(context)
    /** SoundPool by default (reliable on this watch); `--es engine mixer` selects the AudioTrack mixer. */
    @Volatile var sound: SoundOutput = pool
    val haptics = Haptics(context)
    val sensor = TapSensor(context)
    val detector = TapDetector(settings.detectorConfig())
    val sensorDebug = com.kant.wearpiano.sensor.SensorDebug(File(context.filesDir, "sensorlogs"))
    val store = RecordingStore(File(context.filesDir, "recordings"))
    val recorder = Recorder()
    val main = Handler(Looper.getMainLooper())

    var loadProgress by mutableFloatStateOf(0f)
    var recording by mutableStateOf(false)
    var lastSaved by mutableStateOf<String?>(null)

    /** Lit keys: midi → time lit (uptime ms). Mutated on the main thread only. */
    val lights = mutableStateMapOf<Int, Long>()

    fun now() = SystemClock.elapsedRealtime()

    fun applyVolume() { sound.masterVolume = settings.volume / AppSettings.MAX_VOLUME.toFloat() }

    fun light(midi: Int) {
        val t = SystemClock.uptimeMillis()
        lights[midi] = t
        main.postDelayed({ if (lights[midi] == t) lights.remove(midi) }, 260)
    }

    /** Play a note (thread-safe), record it, and light its key. Returns the voice. */
    fun playNote(writtenMidi: Int, velocity: Float, eventNs: Long = 0L): Int {
        val v = if (velocitySensing) velocity else 1.0f
        val sounding = writtenMidi + transpose
        val voice = sound.playAt(sounding, v, eventNs)
        // our own speaker sound must not count as a tap (absolute time, sensor clock base)
        if (voice != 0) detector.onOwnNote(SystemClock.elapsedRealtimeNanos(), durationMs[(sounding - 36).coerceIn(0, durationMs.size - 1)])
        sensorDebug.marks++
        recorder.record(now(), sounding, v)
        main.post { light(writtenMidi) }
        return voice
    }

    fun toggleRecording(title: String) {
        if (!recording) {
            recorder.start(now()); recording = true; lastSaved = null
        } else {
            val ev = recorder.stop(); recording = false
            val r = store.save(title, System.currentTimeMillis(), ev)
            lastSaved = r?.let { "已保存 ${it.events.size} 个音" } ?: "没有录到音符"
        }
    }

    fun stopRecordingIfActive(title: String) { if (recording) toggleRecording(title) }

    fun syncDetector() { detector.config = settings.detectorConfig() }

    // plain copies of settings for the sensor thread (no Compose state reads per event)
    @Volatile var velocitySensing = settings.velocitySensing
    @Volatile var transpose = settings.transpose
    @Volatile var sustain = settings.sustain
    @Volatile var haptic = settings.haptic
    fun syncHot() { velocitySensing = settings.velocitySensing; transpose = settings.transpose; sustain = settings.sustain; haptic = settings.haptic }
    private val durationMs = IntArray(61) { (com.kant.wearpiano.audio.PianoSynth.durationFor(36 + it) * 1000).toInt() + 300 }  // + output latency margin

    /** Session-only: write raw sensor CSV (set by the debug intent extra or the settings toggle). */
    @Volatile var sensorLogSession = false

    /** Bezel: one detent = one system media-volume step; shows the on-screen arc. */
    var volumeShownAt by mutableStateOf(0L)
    fun stepMediaVolume(d: Int) {
        runCatching {
            audio.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,
                if (d > 0) android.media.AudioManager.ADJUST_RAISE else android.media.AudioManager.ADJUST_LOWER, 0)
        }
        refreshMediaVolume()
        volumeShownAt = SystemClock.uptimeMillis()
    }

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
    var mediaVolume by mutableIntStateOf(0)
    val mediaMax: Int get() = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)

    fun refreshMediaVolume() { mediaVolume = audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) }

    /** Set the system media (STREAM_MUSIC) volume to maximum. */
    fun maxMediaVolume(showUi: Boolean) {
        runCatching {
            audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, mediaMax,
                if (showUi) android.media.AudioManager.FLAG_SHOW_UI else 0)
        }
        refreshMediaVolume()
    }
}

/**
 * Tap-along game: every tap plays the next note of the song. Called from the sensor thread
 * (or the UI thread for on-screen taps); state is guarded and the UI is poked via [version].
 */
class TapGame(private val app: PianoApp) {
    var song: Song = Songs.byId(app.settings.songId)
        private set
    @Volatile var index = 0
        private set
    @Volatile var finished = false
        private set
    val scorer = RhythmScorer()
    private var lastVoice = 0
    var lastStrength by mutableFloatStateOf(0f)
    /** Bumped whenever game state changes so Compose recomposes. */
    var version by mutableIntStateOf(0)
        private set

    fun load(s: Song) = synchronized(this) { song = s; restartLocked() }.also { bump() }

    fun restart() = synchronized(this) { restartLocked() }.also { bump() }

    private fun restartLocked() { index = 0; finished = false; scorer.reset() }

    /** @param timeMs monotonic time of the tap (sensor timestamp / elapsedRealtime). */
    /** @param eventNs input time (SensorEvent.timestamp / elapsedRealtimeNanos). Called directly
     *  on the sensor thread: the note starts here, the UI is only poked afterwards. */
    fun onTap(eventNs: Long, strength: Float, src: String = "sensor") {
        val timeMs = eventNs / 1_000_000
        synchronized(this) {
            if (finished) { restartLocked() }
            val note = song.notes[index]
            if (!app.sustain) app.sound.damp(lastVoice)
            lastVoice = app.playNote(note.midi, strength, eventNs)
            android.util.Log.i("PIANO_TRIG", "TRIG src=$src t=${eventNs / 1_000_000} idx=$index midi=${note.midi} voice=$lastVoice in->play=${(SystemClock.elapsedRealtimeNanos() - eventNs) / 100_000 / 10.0}ms")
            scorer.onTap(timeMs, note.beats)
            index++
            if (index >= song.notes.size) finished = true
        }
        app.main.post { lastStrength = strength; bump() }
    }

    private fun bump() { app.main.post { version++ } }
}
