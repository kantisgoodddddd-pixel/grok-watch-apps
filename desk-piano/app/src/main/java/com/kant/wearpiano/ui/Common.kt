package com.kant.wearpiano.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Text
import kotlin.math.abs

/** Small round icon-like button with a text glyph. */
@Composable
fun RoundButton(glyph: String, onClick: () -> Unit, modifier: Modifier = Modifier, bg: Color = Palette.chip, fg: Color = Color.White, size: Dp = 30.dp, fontSize: TextUnit = 14.sp) {
    Box(
        modifier.size(size).clip(CircleShape).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(glyph, color = fg, fontSize = fontSize, fontWeight = FontWeight.Bold) }
}

/** Pill button with label. */
@Composable
fun Pill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, bg: Color = Palette.chip, fg: Color = Color.White, fontSize: TextUnit = 11.sp) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(bg).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = fg, fontSize = fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

/** Rotating bezel / crown → step callback (+1 / -1 per detent-ish). */
fun Modifier.rotarySteps(focus: FocusRequester, onStep: (Int) -> Unit): Modifier {
    var acc = 0f
    return this
        .onRotaryScrollEvent { e ->
            acc += e.verticalScrollPixels
            while (abs(acc) >= 40f) {
                val s = if (acc > 0) 1 else -1
                onStep(s); acc -= s * 40f
            }
            true
        }
        .focusRequester(focus)
        .focusable()
}

@Composable
fun rememberAutoFocus(): FocusRequester {
    val f = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { f.requestFocus() } }
    return f
}

/** Bezel volume indicator: an arc along the round edge + "音量 n/max", shown ~1.5 s after a change. */
@Composable
fun VolumeArc(app: com.kant.wearpiano.PianoApp) {
    val shownAt = app.volumeShownAt
    var visible by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(shownAt) {
        if (shownAt == 0L) return@LaunchedEffect
        visible = true
        kotlinx.coroutines.delay(1500)
        visible = false
    }
    if (!visible) return
    val level = app.mediaVolume; val max = app.mediaMax.coerceAtLeast(1)
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
        androidx.compose.foundation.Canvas(androidx.compose.ui.Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.035f
            val inset = stroke / 2 + 2f
            val tl = androidx.compose.ui.geometry.Offset(inset, inset)
            val sz = androidx.compose.ui.geometry.Size(size.width - 2 * inset, size.height - 2 * inset)
            val st = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            // right-hand arc from bottom (60°) to top (-60°), 120° total
            drawArc(androidx.compose.ui.graphics.Color(0x44FFFFFF), 60f, -120f, false, tl, sz, style = st)
            drawArc(Palette.gold, 60f, -120f * level / max, false, tl, sz, style = st)
        }
        androidx.wear.compose.material.Text(
            "🔊 $level/$max", color = androidx.compose.ui.graphics.Color.White, fontSize = 13.sp,
            modifier = androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.Center)
                .background(androidx.compose.ui.graphics.Color(0xCC1A0B3D), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
