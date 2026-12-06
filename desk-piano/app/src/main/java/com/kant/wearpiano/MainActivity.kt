package com.kant.wearpiano

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.material.MaterialTheme
import com.kant.wearpiano.music.Songs
import com.kant.wearpiano.ui.CalibrationScreen
import com.kant.wearpiano.ui.FreePlayScreen
import com.kant.wearpiano.ui.HomeScreen
import com.kant.wearpiano.ui.RecordingsScreen
import com.kant.wearpiano.ui.SettingsScreen
import com.kant.wearpiano.ui.SongsScreen
import com.kant.wearpiano.ui.TapPlayScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var app: PianoApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        app = PianoApp(applicationContext)
        app.applyVolume()
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        if (app.settings.maxMediaOnStart) app.maxMediaVolume(showUi = false) else app.refreshMediaVolume()
        app.mixer.usageOverride = intent?.getIntExtra("usage", -1) ?: -1
        app.mixer.perfOverride = intent?.getIntExtra("perf", -1) ?: -1
        if (intent?.getStringExtra("engine") == "mixer") {
            app.sound = app.mixer
            lifecycleScope.launch { app.mixer.init { app.main.post { app.loadProgress = it } } }
        } else {
            app.sound = app.pool
            lifecycleScope.launch { app.pool.init { app.main.post { app.loadProgress = it } } }
        }
        app.applyVolume()
        val start = intent?.getStringExtra("screen") ?: "home"   // used for screenshots / deep links
        // debug: `am start ... --ez sensorlog true` logs raw sensor CSV for this session only
        app.sensorLogSession = intent?.getBooleanExtra("sensorlog", false) == true

        setContent {
            MaterialTheme {
                val stack = remember { mutableStateListOf(*(if (start == "home") arrayOf("home") else arrayOf("home", start))) }
                val game = remember { TapGame(app) }
                val st = app.settings
                LaunchedEffect(st.velocitySensing, st.transpose, st.sustain, st.haptic) { app.syncHot() }
                fun go(s: String) { stack.add(s) }
                fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) else finish() }
                BackHandler(enabled = true) { back() }
                val top = stack.last()
                LaunchedEffect(app.settings.songId) { game.load(Songs.byId(app.settings.songId)) }
                when (top) {
                    "home" -> HomeScreen(app, ::go)
                    "tap" -> TapPlayScreen(app, game, ::back, { go("settings") }, { go("songs") })
                    "free" -> FreePlayScreen(app, ::back) { go("settings") }
                    "songs" -> SongsScreen(app) { back(); if (stack.last() != "tap") go("tap") }
                    "recordings" -> RecordingsScreen(app)
                    "settings" -> SettingsScreen(app, ::go)
                    "calibrate" -> CalibrationScreen(app) { back() }
                }
            }
        }
    }

    override fun onResume() { super.onResume(); if (::app.isInitialized) app.refreshMediaVolume() }

    override fun onDestroy() {
        super.onDestroy()
        app.sensor.stop()
        if (isFinishing) app.sound.release()
    }
}
