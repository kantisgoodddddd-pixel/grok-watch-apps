package com.kant.wearpiano.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CompactChip
import androidx.wear.compose.material.InlineSlider
import androidx.wear.compose.material.InlineSliderDefaults
import androidx.wear.compose.material.ListHeader
import androidx.wear.compose.material.Switch
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.ToggleChip
import androidx.wear.compose.material.ToggleChipDefaults
import com.kant.wearpiano.PianoApp
import com.kant.wearpiano.music.Songs
import com.kant.wearpiano.rec.Recording
import com.kant.wearpiano.sensor.TapCalibrator
import com.kant.wearpiano.sensor.TapDetector
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
private fun MenuChip(label: String, secondary: String? = null, icon: String? = null, highlight: Boolean = false, onClick: () -> Unit) {
    Chip(
        onClick = onClick,
        label = { Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) },
        secondaryLabel = secondary?.let { { Text(it, fontSize = 10.sp, maxLines = 1, color = Palette.dim) } },
        icon = icon?.let { { Text(it, fontSize = 18.sp) } },
        colors = if (highlight) ChipDefaults.gradientBackgroundChipColors(startBackgroundColor = Palette.chipHi, endBackgroundColor = Color(0xFF8A3FFC))
        else ChipDefaults.chipColors(backgroundColor = Palette.chip),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Screen(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Palette.background)) { content() }
}

@Composable
fun HomeScreen(app: PianoApp, go: (String) -> Unit) {
    val state = rememberScalingLazyListState()
    Screen {
        ScalingLazyColumn(state = state, modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🎹 桌面钢琴", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("Desk Piano", color = Palette.accent2, fontSize = 10.sp)
                }
            }
            if (app.loadProgress < 1f) item { Text("正在生成音色… ${(app.loadProgress * 100).toInt()}%", color = Palette.gold, fontSize = 10.sp) }
            if (app.mediaVolume < app.mediaMax) item {
                MenuChip("声音调到最大", "媒体音量 ${app.mediaVolume}/${app.mediaMax} · 点一下", "🔊", highlight = true) { app.maxMediaVolume(true) }
            }
            item { MenuChip("敲桌弹奏", "Tap mode · ${Songs.byId(app.settings.songId).title}", "👆", highlight = true) { go("tap") } }
            item { MenuChip("自由弹奏", "Free play · 滑动刮奏", "🎹") { go("free") } }
            item { MenuChip("选歌", "Songs · ${Songs.all.size} 首", "🎵") { go("songs") } }
            item { MenuChip("我的录音", "Recordings", "⏺") { go("recordings") } }
            item { MenuChip("设置", "Settings", "⚙") { go("settings") } }
            item { MenuChip("桌面校准（可选）", "Calibrate desk", "🎯") { go("calibrate") } }
        }
    }
}

@Composable
fun SongsScreen(app: PianoApp, onPicked: () -> Unit) {
    Screen {
        ScalingLazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            item { ListHeader { Text("选歌 Songs · ${Songs.all.size} 首", color = Color.White, fontWeight = FontWeight.Bold) } }
            for (cat in Songs.categories) {
                val list = Songs.all.filter { it.category == cat }
                if (list.isEmpty()) continue
                item { Text(cat, color = Palette.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp)) }
                for (song in list) item {
                    val sel = song.id == app.settings.songId
                    MenuChip((if (sel) "✓ " else "") + song.title, "${song.subtitle} · ${song.notes.size}音", highlight = sel) {
                        app.settings.songId = song.id; onPicked()
                    }
                }
            }
        }
    }
}

private fun fmt(ms: Long): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }

@Composable
fun RecordingsScreen(app: PianoApp) {
    var list by remember { mutableStateOf(app.store.list()) }
    var playing by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }

    fun play(r: Recording) {
        job?.cancel()
        if (playing == r.name) { playing = null; return }
        playing = r.name
        job = scope.launch {
            val start = System.nanoTime()
            for ((i, e) in r.events.withIndex()) {
                val wait = e.timeMs - (System.nanoTime() - start) / 1_000_000
                if (wait > 0) delay(wait)
                app.sound.play(e.midi, e.velocity)
                progress = i + 1
            }
            delay(800); playing = null
        }
    }
    DisposableEffect(Unit) { onDispose { job?.cancel() } }

    Screen {
        ScalingLazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            item { ListHeader { Text("我的录音 Recordings", color = Color.White, fontWeight = FontWeight.Bold) } }
            if (list.isEmpty()) item {
                Text("还没有录音。\n在弹奏界面点「● 录制」开始。", color = Palette.dim, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
            for (r in list) {
                item {
                    val isPlaying = playing == r.name
                    val date = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date(r.createdAt))
                    MenuChip(
                        r.title, if (isPlaying) "▶ 播放中 $progress/${r.events.size}" else "$date · ${fmt(r.durationMs)} · ${r.events.size}音",
                        if (isPlaying) "■" else "▶", highlight = isPlaying,
                    ) { play(r) }
                }
                item {
                    CompactChip(onClick = {
                        if (playing == r.name) { job?.cancel(); playing = null }
                        app.store.delete(r.name); list = app.store.list()
                    }, label = { Text("删除 Delete", fontSize = 10.sp) }, colors = ChipDefaults.chipColors(backgroundColor = Color(0xFF4A1530)))
                }
            }
        }
    }
}

@Composable
private fun SliderRow(title: String, value: Int, range: IntProgression, onChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = Color.White, fontSize = 12.sp)
        InlineSlider(
            value = value, onValueChange = onChange, valueProgression = range,
            decreaseIcon = { Text("−", fontSize = 18.sp) }, increaseIcon = { Text("+", fontSize = 18.sp) },
            segmented = false, modifier = Modifier.height(40.dp),
        )
    }
}

@Composable
private fun Toggle(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    ToggleChip(
        checked = checked, onCheckedChange = onChange,
        label = { Text(title, fontSize = 13.sp) },
        secondaryLabel = sub?.let { { Text(it, fontSize = 10.sp, color = Palette.dim) } },
        toggleControl = { Switch(checked = checked) },
        colors = ToggleChipDefaults.toggleChipColors(checkedStartBackgroundColor = Palette.chipHi, checkedEndBackgroundColor = Palette.chipHi, uncheckedStartBackgroundColor = Palette.chip, uncheckedEndBackgroundColor = Palette.chip),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun SettingsScreen(app: PianoApp, go: (String) -> Unit) {
    val s = app.settings
    Screen {
        ScalingLazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            item { ListHeader { Text("设置 Settings", color = Color.White, fontWeight = FontWeight.Bold) } }
            item { SliderRow("音量 Volume ${s.volume}", s.volume, 0..20) { s.volume = it; app.applyVolume() } }
            item { SliderRow("敲击灵敏度 Sensitivity ${s.sensitivity}", s.sensitivity, 1..10) { s.sensitivity = it; app.syncDetector() } }
            item { SliderRow("最短间隔 ${s.debounceMs}ms", s.debounceMs, 80..300 step 10) { s.debounceMs = it; app.syncDetector() } }
            item { Toggle("防误触（默认关）", "开 = 手臂移动时不触发", s.quietGate) { s.quietGate = it; app.syncDetector() } }
            item { Toggle("力度感应", "敲得重稍大声（轻敲也很响）", s.velocitySensing) { s.velocitySensing = it } }
            item { Toggle("启动时媒体音量最大", "打开 App 自动调到最大", s.maxMediaOnStart) { s.maxMediaOnStart = it } }
            item { MenuChip("媒体音量调到最大", "现在 ${app.mediaVolume}/${app.mediaMax}", "🔊") { app.maxMediaVolume(true) } }
            item { Toggle("延音 Sustain", "关 = 下一个音时止住上一个", s.sustain) { s.sustain = it } }
            item { Toggle("敲击震动", "每次敲击轻震（默认关）", s.haptic) { s.haptic = it } }
            item { SliderRow("移调 Transpose ${if (s.transpose >= 0) "+" else ""}${s.transpose}", s.transpose, -12..12) { s.transpose = it } }
            item { Toggle("节拍器 Metronome", "弹奏界面里打拍子", s.metronome) { s.metronome = it } }
            item {
                val names = listOf("声音 Sound", "震动 Wrist tick", "声音+震动")
                MenuChip("节拍器方式", names[s.metronomeMode], "♩") { s.metronomeMode = (s.metronomeMode + 1) % 3 }
            }
            item { SliderRow("速度 Tempo ${s.bpm} BPM", s.bpm, 40..200 step 5) { s.bpm = it } }
            item { MenuChip("桌面校准", "阈值 %.2f".format(s.baseThreshold), "🎯") { go("calibrate") } }
            item { Toggle("传感器日志（调试）", "记录原始加速度到文件", s.sensorLog) { s.sensorLog = it } }
            item { MenuChip("恢复敲击默认设置", "一敲一音 · 灵敏度${TapDetector.DEFAULT_SENSITIVITY} · 间隔${TapDetector.DEFAULT_REFRACTORY_MS}ms", "↺") {
                s.sensitivity = TapDetector.DEFAULT_SENSITIVITY; s.debounceMs = TapDetector.DEFAULT_REFRACTORY_MS; s.quietGate = false
                s.baseThreshold = TapDetector.DEFAULT_BASE_THRESHOLD; app.syncDetector()
            } }
            item {
                Text(
                    "音色：设备上实时合成（加亮 1–4 kHz + 八度叠加 + 柔和限幅），无第三方采样。\n表圈/表冠：弹奏时调 App 音量。",
                    color = Palette.dim, fontSize = 9.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp)
                )
            }
        }
    }
}

@Composable
fun CalibrationScreen(app: PianoApp, onDone: () -> Unit) {
    var phase by remember { mutableStateOf(TapCalibrator.Phase.NOISE) }
    var taps by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<Double?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    DisposableEffect(attempt) {
        val cal = TapCalibrator(3)
        phase = TapCalibrator.Phase.NOISE; taps = 0; result = null
        app.sensor.start { t, x, y, z ->
            val before = cal.tapsDone
            val p = cal.onSample(t, x, y, z)
            if (cal.tapsDone != before) app.sound.play(60 + listOf(0, 4, 7)[before.coerceAtMost(2)], 0.8f)
            app.main.post { phase = p; taps = cal.tapsDone; if (p == TapCalibrator.Phase.DONE) result = cal.result }
        }
        onDispose { app.sensor.stop() }
    }
    LaunchedEffect(result) {
        result?.let { app.settings.baseThreshold = it; app.settings.sensitivity = TapDetector.DEFAULT_SENSITIVITY; app.settings.calibrated = true; app.syncDetector() }
    }

    Screen {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("🎯 桌面校准", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            when (phase) {
                TapCalibrator.Phase.NOISE -> Text("把手腕平放在桌上\n保持不动…", color = Palette.dim, fontSize = 13.sp, textAlign = TextAlign.Center)
                TapCalibrator.Phase.TAPS -> {
                    Text("用手指敲桌面 3 下\n（正常弹琴的力度）", color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(3) { i ->
                            Box(Modifier.size(16.dp).clip(CircleShape).background(if (i < taps) Palette.ok else Color(0x44FFFFFF)))
                        }
                    }
                }
                TapCalibrator.Phase.DONE -> {
                    Text("完成！Done", color = Palette.ok, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("阈值 threshold %.2f".format(result ?: 0.0), color = Palette.dim, fontSize = 10.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("重试", { attempt++ })
                Pill(if (phase == TapCalibrator.Phase.DONE) "好 OK" else "跳过", {
                    if (phase != TapCalibrator.Phase.DONE && !app.settings.calibrated) {
                        app.settings.baseThreshold = TapDetector.DEFAULT_BASE_THRESHOLD; app.syncDetector()
                    }
                    onDone()
                }, bg = Palette.chipHi)
            }
        }
    }
}
