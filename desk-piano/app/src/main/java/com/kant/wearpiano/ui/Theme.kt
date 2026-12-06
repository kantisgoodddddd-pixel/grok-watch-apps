package com.kant.wearpiano.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object Palette {
    val bgTop = Color(0xFF3A1078)
    val bgBottom = Color(0xFF0E0628)
    val accent = Color(0xFFB57BFF)
    val accent2 = Color(0xFF4DF2FF)
    val gold = Color(0xFFFFD54F)
    val rec = Color(0xFFFF4D6D)
    val ok = Color(0xFF5CFF9D)
    val chip = Color(0xFF2B1660)
    val chipHi = Color(0xFF5B2BB5)
    val text = Color.White
    val dim = Color(0xFFBFB3E0)
    val blackKey = Color(0xFF1A1033)

    val background = Brush.verticalGradient(listOf(bgTop, bgBottom))

    /** Bright colour per pitch class for falling blocks / lit keys. */
    private val pcColors = listOf(
        Color(0xFFFF5C8A), Color(0xFFFF7A59), Color(0xFFFFA94D), Color(0xFFFFD54F),
        Color(0xFFC6F35C), Color(0xFF5CFF9D), Color(0xFF4DF2FF), Color(0xFF4DA6FF),
        Color(0xFF7B7BFF), Color(0xFFB57BFF), Color(0xFFE07BFF), Color(0xFFFF7BD5),
    )
    fun forNote(midi: Int): Color = pcColors[((midi % 12) + 12) % 12]
}
