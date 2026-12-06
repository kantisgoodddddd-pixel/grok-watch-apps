package com.kant.wearpiano.music

/** Helpers for MIDI note numbers (60 = C4 = middle C). */
object Notes {
    private val NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val PC = mapOf(
        "C" to 0, "C#" to 1, "DB" to 1, "D" to 2, "D#" to 3, "EB" to 3, "E" to 4, "F" to 5,
        "F#" to 6, "GB" to 6, "G" to 7, "G#" to 8, "AB" to 8, "A" to 9, "A#" to 10, "BB" to 10, "B" to 11
    )

    fun name(midi: Int): String = NAMES[((midi % 12) + 12) % 12] + (Math.floorDiv(midi, 12) - 1)

    /** Parses names like "C4", "D#5", "Bb3". */
    fun parse(name: String): Int {
        val m = Regex("^([A-Ga-g][#bB]?)(-?\\d)$").matchEntire(name.trim())
            ?: throw IllegalArgumentException("Bad note: $name")
        val pc = PC[m.groupValues[1].uppercase()] ?: throw IllegalArgumentException("Bad note: $name")
        return (m.groupValues[2].toInt() + 1) * 12 + pc
    }

    fun isBlack(midi: Int): Boolean = when (((midi % 12) + 12) % 12) {
        1, 3, 6, 8, 10 -> true
        else -> false
    }

    fun frequency(midi: Int): Double = 440.0 * Math.pow(2.0, (midi - 69) / 12.0)

    /** Jianpu-style solfege number for C major, useful for Chinese learners. */
    fun solfege(midi: Int): String = when (((midi % 12) + 12) % 12) {
        0 -> "1"; 1 -> "#1"; 2 -> "2"; 3 -> "#2"; 4 -> "3"; 5 -> "4"
        6 -> "#4"; 7 -> "5"; 8 -> "#5"; 9 -> "6"; 10 -> "#6"; else -> "7"
    }
}
