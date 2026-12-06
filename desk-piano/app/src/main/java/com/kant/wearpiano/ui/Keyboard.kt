package com.kant.wearpiano.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import com.kant.wearpiano.music.Notes

/** Geometry of a keyboard spanning white keys [lowWhite]..[highWhite] (inclusive). */
class KeyboardLayout(lowWhite: Int, highWhite: Int) {
    val low = if (Notes.isBlack(lowWhite)) lowWhite - 1 else lowWhite
    val high = if (Notes.isBlack(highWhite)) highWhite + 1 else highWhite
    val whites: List<Int> = (low..high).filter { !Notes.isBlack(it) }
    val blacks: List<Int> = (low..high).filter { Notes.isBlack(it) }

    fun contains(midi: Int) = midi in low..high

    fun rect(midi: Int, w: Float, h: Float): Rect {
        val ww = w / whites.size
        return if (!Notes.isBlack(midi)) {
            val i = whites.indexOf(midi)
            Rect(i * ww, 0f, (i + 1) * ww, h)
        } else {
            val i = whites.indexOf(midi - 1)
            val bw = ww * 0.62f
            val cx = (i + 1) * ww
            Rect(cx - bw / 2, 0f, cx + bw / 2, h * 0.6f)
        }
    }

    fun hit(x: Float, y: Float, w: Float, h: Float): Int? {
        if (x < 0 || x >= w || y < 0 || y >= h) return null
        for (b in blacks) if (rect(b, w, h).contains(Offset(x, y))) return b
        val i = (x / (w / whites.size)).toInt().coerceIn(0, whites.size - 1)
        return whites[i]
    }

    companion object {
        /** A layout covering [lo]..[hi] with at least [minWhites] white keys. */
        fun covering(lo: Int, hi: Int, minWhites: Int = 8): KeyboardLayout {
            var a = if (Notes.isBlack(lo)) lo - 1 else lo
            var b = if (Notes.isBlack(hi)) hi + 1 else hi
            var flip = true
            while ((a..b).count { !Notes.isBlack(it) } < minWhites) {
                if (flip) { b++; while (Notes.isBlack(b)) b++ } else { a--; while (Notes.isBlack(a)) a-- }
                flip = !flip
            }
            return KeyboardLayout(a, b)
        }
    }
}

/**
 * Piano keyboard. [lit] = notes to highlight (with colour), [guide] = next note outline.
 * When [onPress] is set the keyboard is playable with multi-touch + glissando.
 */
@Composable
fun PianoKeyboard(
    layout: KeyboardLayout,
    lit: Set<Int>,
    modifier: Modifier = Modifier,
    guide: Int? = null,
    showLabels: Boolean = true,
    onPress: ((midi: Int, velocity: Float, pointer: Long) -> Unit)? = null,
    onRelease: ((midi: Int, pointer: Long) -> Unit)? = null,
) {
    var pressed by remember { mutableStateOf(emptySet<Int>()) }
    val press by rememberUpdatedState(onPress)
    val release by rememberUpdatedState(onRelease)
    val input = if (onPress == null) Modifier else Modifier.pointerInput(layout) {
        awaitPointerEventScope {
            val active = HashMap<PointerId, Int>()
            while (true) {
                val ev = awaitPointerEvent()
                val w = size.width.toFloat(); val h = size.height.toFloat()
                for (c in ev.changes) {
                    if (c.pressed) {
                        val n = layout.hit(c.position.x, c.position.y, w, h)
                        val prev = active[c.id]
                        if (n != null && prev != n) {
                            if (prev != null) release?.invoke(prev, c.id.value)
                            active[c.id] = n
                            // lower on the key = more leverage = louder
                            val vel = (0.55f + 0.45f * (c.position.y / h)).coerceIn(0.4f, 1f)
                            press?.invoke(n, vel, c.id.value)
                        }
                        c.consume()
                    } else {
                        active.remove(c.id)?.let { release?.invoke(it, c.id.value) }
                    }
                }
                pressed = active.values.toSet()
            }
        }
    }
    Box(modifier.then(input)) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width; val h = size.height
            val r = CornerRadius(w / layout.whites.size * 0.18f)
            for (m in layout.whites) {
                val rc = layout.rect(m, w, h)
                val on = m in lit || m in pressed
                val col = if (on) Palette.forNote(m) else Color(0xFFF7F4FF)
                drawRoundRect(col, Offset(rc.left + 1f, rc.top), Size(rc.width - 2f, rc.height), r)
                if (on) drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(rc.left + 1f, rc.top), Size(rc.width - 2f, rc.height * 0.25f), r)
                if (guide == m && !on) drawRoundRect(Palette.forNote(m), Offset(rc.left + 3f, rc.top + 2f), Size(rc.width - 6f, rc.height - 4f), r, style = Stroke(width = 4f))
                if (showLabels && m % 12 == 0) {
                    val p = android.graphics.Paint().apply {
                        color = android.graphics.Color.rgb(90, 70, 140); textSize = rc.width * 0.42f
                        textAlign = android.graphics.Paint.Align.CENTER; isAntiAlias = true; isFakeBoldText = true
                    }
                    drawContext.canvas.nativeCanvas.drawText(Notes.name(m), rc.center.x, rc.bottom - rc.width * 0.25f, p)
                }
            }
            for (m in layout.blacks) {
                val rc = layout.rect(m, w, h)
                val on = m in lit || m in pressed
                drawRoundRect(if (on) Palette.forNote(m) else Palette.blackKey, rc.topLeft, rc.size, CornerRadius(rc.width * 0.15f))
                if (guide == m && !on) drawRoundRect(Palette.forNote(m), rc.topLeft + Offset(2f, 2f), Size(rc.width - 4f, rc.height - 4f), CornerRadius(rc.width * 0.15f), style = Stroke(width = 3f))
            }
        }
    }
}
