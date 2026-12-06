package com.kant.wearpiano

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.wear.compose.material.MaterialTheme
import com.github.takahirom.roborazzi.captureRoboImage
import com.kant.wearpiano.music.Songs
import com.kant.wearpiano.rec.NoteEvent
import com.kant.wearpiano.ui.CalibrationScreen
import com.kant.wearpiano.ui.FreePlayScreen
import com.kant.wearpiano.ui.HomeScreen
import com.kant.wearpiano.ui.RecordingsScreen
import com.kant.wearpiano.ui.SettingsScreen
import com.kant.wearpiano.ui.SongsScreen
import com.kant.wearpiano.ui.TapPlayScreen
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSensor

/** Renders every screen on a 454×454 px round watch (Wear OS large round, like Galaxy Watch5 44 mm). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w227dp-h227dp-round-watch-xhdpi")
class ScreenshotTest {
    private lateinit var app: PianoApp
    private val dir = System.getProperty("roborazzi.output.dir") ?: "build/shots"

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        shadowOf(sm).addSensor(ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER))
        ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        app = PianoApp(ctx)
        app.loadProgress = 1f
    }

    /** Round mask so the PNG looks like the real watch face. */
    private fun shot(name: String, content: @Composable () -> Unit) {
        captureRoboImage("$dir/$name.png") {
            MaterialTheme {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.fillMaxSize().clip(CircleShape)) { content() }
                }
            }
        }
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @Test fun s1_home_first_run() = shot("01_home_首页") { HomeScreen(app) {} }

    @Test fun s2_tap_mode() {
        app.settings.calibrated = true
        val game = TapGame(app)
        game.load(Songs.byId("ode"))
        var t = 0L
        repeat(9) { i -> game.onTap(t, 0.8f); t += (game.song.notes[i].beats * 520).toLong() + (i % 3) * 15 }
        idle(); app.lights.clear()
        app.light(game.song.notes[8].midi)
        shot("02_tap_敲桌弹奏") { TapPlayScreen(app, game, {}, {}, {}) }
    }

    @Test fun s3_tap_mode_finished() {
        val game = TapGame(app)
        game.load(Songs.byId("twinkle"))
        var t = 0L
        for (n in game.song.notes) { game.onTap(t, 0.8f); t += (n.beats * 480).toLong() }
        idle(); app.lights.clear(); app.light(60)
        shot("03_tap_完成得分") { TapPlayScreen(app, game, {}, {}, {}) }
    }

    @Test fun s4_free_play() {
        app.light(64); app.light(67); app.light(72)
        shot("04_free_自由弹奏") { FreePlayScreen(app, {}, {}) }
    }

    @Config(qualifiers = "w192dp-h192dp-round-watch-xhdpi")
    @Test fun s10_free_small_watch() = shot("10_free_小表盘40mm") { FreePlayScreen(app, {}, {}) }

    @Test fun s5_songs() = shot("05_songs_选歌") { SongsScreen(app) {} }

    @Test fun s6_recordings() {
        app.store.save("欢乐颂", 1_762_668_000_000, (0 until 30).map { NoteEvent(it * 480L, 60 + it % 8, 0.8f) })
        app.store.save("自由弹奏", 1_762_671_600_000, (0 until 12).map { NoteEvent(it * 300L, 64 + it % 5, 0.6f) })
        shot("06_recordings_我的录音") { RecordingsScreen(app) }
    }

    @Test fun s7_settings() = shot("07_settings_设置") { SettingsScreen(app) {} }

    @Test fun s8_calibration() = shot("08_calibrate_校准") { CalibrationScreen(app) {} }

    @Config(qualifiers = "w192dp-h192dp-round-watch-xhdpi")
    @Test fun s9_tap_small_watch() {
        val game = TapGame(app)
        game.load(Songs.byId("jasmine"))
        var t = 0L
        repeat(5) { i -> game.onTap(t, 0.8f); t += (game.song.notes[i].beats * 600).toLong() }
        idle(); app.lights.clear(); app.light(game.song.notes[4].midi)
        shot("09_tap_小表盘40mm") { TapPlayScreen(app, game, {}, {}, {}) }
    }
}
