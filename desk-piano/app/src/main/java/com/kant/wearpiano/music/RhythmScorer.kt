package com.kant.wearpiano.music

import kotlin.math.abs

/**
 * Scores how evenly the user taps relative to the written rhythm.
 * Tempo is inferred from the user's own taps (median ms-per-beat), so any speed is fine;
 * only the *relative* note lengths matter.
 */
class RhythmScorer(private val window: Int = 8, private val maxGapMs: Long = 3000) {
    private var lastTapMs: Long = -1
    private var lastBeats: Double = 0.0
    private val msPerBeat = ArrayDeque<Double>()
    private var sum = 0.0
    private var count = 0

    /** Accuracy (0..1) of the most recent interval, or null if not scored. */
    var lastAccuracy: Double? = null
        private set

    val score: Int get() = if (count == 0) 0 else Math.round(sum / count * 100).toInt()
    val scoredTaps: Int get() = count
    val bpm: Int get() = currentMsPerBeat()?.let { Math.round(60000.0 / it).toInt() } ?: 0

    fun reset() {
        lastTapMs = -1; lastBeats = 0.0; msPerBeat.clear(); sum = 0.0; count = 0; lastAccuracy = null
    }

    private fun currentMsPerBeat(): Double? {
        if (msPerBeat.isEmpty()) return null
        val s = msPerBeat.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }

    /**
     * Register a tap that starts a note lasting [beats]. The interval since the previous tap
     * is compared to the previous note's written length.
     */
    fun onTap(timeMs: Long, beats: Double) {
        lastAccuracy = null
        if (lastTapMs >= 0 && lastBeats > 0) {
            val gap = timeMs - lastTapMs
            if (gap in 1..maxGapMs) {
                val ratio = gap / lastBeats
                val tempo = currentMsPerBeat()
                if (tempo != null && msPerBeat.size >= 2) {
                    val acc = (1.0 - abs(ratio / tempo - 1.0) * 2.0).coerceIn(0.0, 1.0)
                    lastAccuracy = acc
                    sum += acc; count++
                }
                msPerBeat.addLast(ratio)
                if (msPerBeat.size > window) msPerBeat.removeFirst()
            }
        }
        lastTapMs = timeMs
        lastBeats = beats
    }

    companion object {
        fun grade(score: Int): String = when {
            score >= 90 -> "完美 Perfect"
            score >= 75 -> "很好 Great"
            score >= 55 -> "不错 Good"
            else -> "继续练 Keep going"
        }
    }
}
