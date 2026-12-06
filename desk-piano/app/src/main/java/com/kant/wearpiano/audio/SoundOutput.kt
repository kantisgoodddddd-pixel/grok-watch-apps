package com.kant.wearpiano.audio

/**
 * Audio back-end abstraction: [PianoEngine] (SoundPool, default: static samples mixed by the
 * system, cannot under-run) or [MixerEngine] (own AudioTrack mixer; under-ran on the Watch6
 * Classic, kept for experiments via `--es engine mixer`).
 */
interface SoundOutput {
    val ready: Boolean
    var masterVolume: Float
    /** Starts a note; returns a voice handle (0 = not played). Must be thread-safe. */
    fun play(midi: Int, velocity: Float): Int
    /** Like [play]; [eventNs] = elapsedRealtimeNanos of the input event (latency stats). */
    fun playAt(midi: Int, velocity: Float, eventNs: Long): Int = play(midi, velocity)
    /** Quickly fades out a voice (used when sustain is off). */
    fun damp(voice: Int)
    fun click(accent: Boolean)
    fun release()
    /** One-line latency / health stats for the PIANO_SENSOR STAT log. */
    fun stats(): String = ""
}
