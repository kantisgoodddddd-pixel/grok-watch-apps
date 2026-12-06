package com.kant.wearpiano.ui

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Text
import com.kant.wearpiano.AppSettings
import com.kant.wearpiano.PianoApp
import com.kant.wearpiano.TapGame
import com.kant.wearpiano.music.Notes
import com.kant.wearpiano.music.RhythmScorer
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** Header row used by both play screens: ‹ back · title · ⚙ */
@Composable
private fun PlayHeader(title: String, onBack: () -> Unit, onSettings: () -> Unit, width: androidx.compose.ui.unit.Dp, onTitle: (() -> Unit)? = null) {
    Row(Modifier.width(width), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        RoundButton("‹", onBack, size = 26.dp, fontSize = 16.sp)
        Text(title, color = if (onTitle != null) Palette.gold else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            modifier = if (onTitle != null) Modifier.clickable(onClick = onTitle) else Modifier)
        RoundButton("⚙", onSettings, size = 26.dp, fontSize = 13.sp)
    }
}

/** Metronome loop (sound and/or silent EFFECT_TICK on the wrist) while [enabled]. */
@Composable
fun MetronomeEffect(app: PianoApp, enabled: Boolean) {
    val bpm = app.settings.bpm
    val mode = app.settings.metronomeMode
    LaunchedEffect(enabled, bpm, mode) {
        if (!enabled) return@LaunchedEffect
        val period = 60_000_000_000L / bpm
        var next = System.nanoTime()
        var beat = 0
        while (isActive) {
            val accent = beat % 4 == 0
            if (mode != 1) app.sound.click(accent)
            if (mode != 0) app.haptics.tick(accent)
            app.detector.blankAt(SystemClock.elapsedRealtimeNanos(), 90)   // ignore our own click / wrist tick
            beat++
            next += period
            delay(((next - System.nanoTime()) / 1_000_000).coerceAtLeast(1))
        }
    }
}

@Composable
private fun VolumeLabel(app: PianoApp) {
    Text("音量 ${app.mediaVolume}/${app.mediaMax} · 转表圈调", color = Palette.dim, fontSize = 9.sp)
}

private const val STALE_NS = 250_000_000L

@Composable
fun TapPlayScreen(app: PianoApp, game: TapGame, onBack: () -> Unit, onSettings: () -> Unit, onSongs: () -> Unit) {
    val s = app.settings
    val focus = rememberAutoFocus()

    // start/stop the accelerometer while this screen is visible
    DisposableEffect(Unit) {
        app.syncDetector()
        app.detector.reset()
        app.syncHot()
        app.sensorDebug.csvEnabled = s.sensorLog || app.sensorLogSession
        app.sensorDebug.audioStats = { app.sound.stats() }
        app.sensorDebug.begin()
        val dbg = app.sensorDebug
        val det = app.detector
        app.sensor.start { t, x, y, z ->
            // sensor thread: detection → note starts right here (mixer slot write); UI only poked after
            val p0 = System.nanoTime()
            val tap = det.onSample(t, x, y, z)
            if (tap != null) {
                if (SystemClock.elapsedRealtimeNanos() - tap.timeNs < STALE_NS) {
                    game.onTap(tap.timeNs, tap.strength.toFloat(), "sensor")
                    if (app.haptic) { app.haptics.noteFeedback(); det.blankAt(SystemClock.elapsedRealtimeNanos(), 80) }
                } else android.util.Log.w("PIANO_SENSOR", "stale tap dropped (sensor backlog)")
            }
            dbg.onSample(t, x, y, z, det, tap, p0)
        }
        onDispose { app.sensor.stop(); dbg.end(); app.stopRecordingIfActive(game.song.title) }
    }
    MetronomeEffect(app, s.metronome)

    @Suppress("UNUSED_VARIABLE") val v = game.version   // recompose on game changes
    val song = game.song
    val idx = game.index
    val layout = remember(song.id) { KeyboardLayout.covering(song.lowest, song.highest, 8) }
    val cum = remember(song.id) { song.notes.runningFold(0.0) { a, n -> a + n.beats } }
    // event-driven: the track steps once per tap (90 ms ease) and is frozen otherwise
    val scroll by animateFloatAsState(cum[idx.coerceAtMost(song.notes.size)].toFloat(), tween(90), label = "scroll")
    val current = song.notes.getOrNull(idx)
    val prev = song.notes.getOrNull(idx - 1)

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Palette.background).rotarySteps(focus) { d -> app.stepMediaVolume(d) },
        contentAlignment = Alignment.TopCenter
    ) {
        val W = maxWidth
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(W * 0.045f))
            PlayHeader("♪ ${song.title}", onBack, onSettings, W * 0.62f, onTitle = onSongs)
            // falling notes + big current-note label; tapping here also advances (screen fallback)
            Box(
                Modifier.width(W * 0.86f).weight(1f).clipToBounds().clickable(remember { MutableInteractionSource() }, null) {
                    game.onTap(SystemClock.elapsedRealtimeNanos(), 0.8f, "screen")
                }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    val pxPerBeat = h / 3.2f
                    for (i in (idx - 2).coerceAtLeast(0) until song.notes.size) {
                        val n = song.notes[i]
                        val bottom = h - (cum[i].toFloat() - scroll) * pxPerBeat
                        val top = bottom - n.beats.toFloat() * pxPerBeat + 3f
                        if (bottom < 0) break
                        if (!layout.contains(n.midi)) continue
                        val kr = layout.rect(n.midi, w, h)
                        val alpha = if (i < idx) 0.25f else 1f
                        val c = Palette.forNote(n.midi)
                        drawRoundRect(
                            Brush.verticalGradient(listOf(c.copy(alpha = alpha), c.copy(alpha = alpha * 0.55f)), top, bottom),
                            Offset(kr.left + 2f, top), Size(kr.width - 4f, (bottom - top).coerceAtLeast(6f)), CornerRadius(6f)
                        )
                    }
                    drawLine(Palette.accent2.copy(alpha = 0.8f), Offset(0f, h - 1f), Offset(w, h - 1f), strokeWidth = 2f)
                }
                Column(Modifier.align(Alignment.TopCenter).padding(top = 2.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xB30E0628)).padding(horizontal = 8.dp, vertical = 1.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (game.finished) {
                        Text("完成! ${game.scorer.score}%", color = Palette.gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(RhythmScorer.grade(game.scorer.score) + " · 再敲一下重来", color = Color.White, fontSize = 9.sp)
                    } else {
                        Text(prev?.let { Notes.name(it.midi + s.transpose) } ?: "敲桌子开始", color = Color.White,
                            fontSize = if (prev != null) 24.sp else 13.sp, fontWeight = FontWeight.Bold)
                        Text("下一个 " + (current?.let { Notes.name(it.midi + s.transpose) + " (" + Notes.solfege(it.midi) + ")" } ?: "-"),
                            color = Palette.dim, fontSize = 9.sp)
                    }
                }
            }
            PianoKeyboard(layout, app.lights.keys, Modifier.width(W * 0.9f).height(W * 0.19f), guide = current?.midi, showLabels = true)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Pill(if (app.recording) "■ 停止" else "● 录制", { app.toggleRecording(song.title) }, bg = if (app.recording) Palette.rec else Palette.chip)
                RoundButton("↺", { game.restart() }, size = 26.dp)
                val sc = game.scorer
                Text(if (sc.scoredTaps > 0) "节奏${sc.score}%\n${sc.bpm}BPM" else "节奏 --", color = Palette.ok, fontSize = 9.sp, lineHeight = 10.sp)
            }
            Text(app.lastSaved ?: "音量 ${app.mediaVolume}/${app.mediaMax} · 转表圈调", color = if (app.lastSaved != null) Palette.gold else Palette.dim, fontSize = 8.sp)
            Spacer(Modifier.height(W * 0.05f))
        }
        if (!app.sensor.available) {
            Text("此设备无加速度计，请点屏幕", color = Palette.rec, fontSize = 9.sp, modifier = Modifier.align(Alignment.Center))
        }
        VolumeArc(app)
    }
}

@Composable
fun FreePlayScreen(app: PianoApp, onBack: () -> Unit, onSettings: () -> Unit) {
    val s = app.settings
    val focus = rememberAutoFocus()
    var octave by remember { mutableStateOf(4) }
    val voices = remember { mutableStateMapOf<Long, Int>() }
    MetronomeEffect(app, s.metronome)
    DisposableEffect(Unit) { onDispose { app.stopRecordingIfActive("自由弹奏") } }

    val low = (octave + 1) * 12
    val layout = remember(octave) { KeyboardLayout(low, low + 16) }   // C..E next octave (10 white keys)

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Palette.background).rotarySteps(focus) { d -> app.stepMediaVolume(d) },
        contentAlignment = Alignment.TopCenter
    ) {
        val W = maxWidth
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(W * 0.045f))
            PlayHeader("自由弹奏", onBack, onSettings, W * 0.62f)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RoundButton("−", { octave = (octave - 1).coerceAtLeast(2) }, size = 26.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("八度 Oct ${octave}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("移调 ${if (s.transpose >= 0) "+" else ""}${s.transpose}", color = Palette.dim, fontSize = 9.sp)
                }
                RoundButton("+", { octave = (octave + 1).coerceAtMost(6) }, size = 26.dp)
            }
            Spacer(Modifier.height(6.dp))
            PianoKeyboard(
                layout, app.lights.keys, Modifier.width(W * 0.88f).height(W * 0.37f),
                onPress = { m, vel, p ->
                    val old = voices[p]
                    if (old != null && !s.sustain) app.sound.damp(old)
                    voices[p] = app.playNote(m, vel)
                },
                onRelease = { _, p -> val vce = voices.remove(p); if (vce != null && !s.sustain) app.sound.damp(vce) },
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Pill(if (app.recording) "■ 停止" else "● 录制", { app.toggleRecording("自由弹奏") }, bg = if (app.recording) Palette.rec else Palette.chip, fontSize = 10.sp)
                Pill(if (s.sustain) "延音开" else "延音关", { s.sustain = !s.sustain }, bg = if (s.sustain) Palette.chipHi else Palette.chip, fontSize = 10.sp)
                Pill(if (s.metronome) "♩${s.bpm}" else "♩关", { s.metronome = !s.metronome }, bg = if (s.metronome) Palette.chipHi else Palette.chip, fontSize = 10.sp)
            }
            Spacer(Modifier.height(3.dp))
            VolumeLabel(app)
            app.lastSaved?.let { Text(it, color = Palette.gold, fontSize = 8.sp) }
        }
        VolumeArc(app)
    }
}
