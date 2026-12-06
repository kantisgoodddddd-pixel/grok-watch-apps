package com.kant.tide

import android.hardware.SensorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.wear.compose.material.MaterialTheme
import com.github.takahirom.roborazzi.captureRoboImage
import com.kant.tide.data.EmbeddedTides
import com.kant.tide.data.GST
import com.kant.tide.data.SavedPoint
import com.kant.tide.ui.AboutScreen
import com.kant.tide.ui.CompassScreen
import com.kant.tide.ui.CompassUiState
import com.kant.tide.ui.NowScreen
import com.kant.tide.ui.SpringScreen
import com.kant.tide.ui.TableScreen
import com.kant.tide.ui.TideApp
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZonedDateTime

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w227dp-h227dp-round-watch-xhdpi")
class ScreenshotTest {
    private val dir = System.getProperty("roborazzi.output.dir") ?: "build/shots"
    private val catalog = EmbeddedTides.catalog
    private val tripAfternoon = ZonedDateTime.of(2026, 11, 12, 16, 0, 0, 0, GST)
    private val tripEvening = ZonedDateTime.of(2026, 11, 12, 21, 30, 0, 0, GST)

    private fun shot(name: String, content: @Composable () -> Unit) {
        captureRoboImage("$dir/$name.png") {
            MaterialTheme {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.fillMaxSize().clip(CircleShape)) { content() }
                }
            }
        }
    }

    @Test
    fun s1_now_trip_afternoon() {
        val day = catalog.day(LocalDate.of(2026, 11, 12))!!
        shot("01_now_此刻潮汐") {
            NowScreen(catalog, day, tripAfternoon, canPrev = true, canNext = true)
        }
    }

    @Test
    fun s2_table() = shot("02_table_时刻表") { TableScreen(catalog, tripAfternoon.toLocalDate()) }

    @Test
    fun s3_spring() = shot("03_spring_大潮小潮") { SpringScreen(catalog, tripAfternoon) }

    @Test
    fun s4_compass() {
        val state = CompassUiState(
            headingDeg = 32f,
            accuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
            myLat = 24.50,
            myLon = 54.38,
            parking = SavedPoint("parking", "停车点", 24.52, 54.38, 0L),
            start = SavedPoint("start", "起点", 24.495, 54.385, 0L),
            locating = false,
            locationError = null,
        )
        shot("04_compass_指南针") { CompassScreen(state, {}, {}) }
    }

    @Test
    fun s5_about() = shot("05_about_关于") { AboutScreen(catalog) }

    @Test
    fun s6_now_evening() {
        val day = catalog.day(LocalDate.of(2026, 11, 12))!!
        shot("06_now_夜间低潮") {
            NowScreen(catalog, day, tripEvening, canPrev = true, canNext = true)
        }
    }

    @Test
    fun s7_full_app_now() = shot("07_app_首页") {
        TideApp(catalog = catalog, now = tripAfternoon, initialPage = 0)
    }
}
