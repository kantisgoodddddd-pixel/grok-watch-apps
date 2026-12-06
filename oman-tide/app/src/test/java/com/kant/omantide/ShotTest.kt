package com.kant.omantide

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w227dp-h227dp-round-watch-xhdpi")
class ShotTest {
    private val dir = System.getProperty("roborazzi.output.dir") ?: "build/shots"
    private fun t(s: String) = LocalDateTime.parse(s).atZone(ZoneId.of("Asia/Muscat")).toInstant().toEpochMilli()
    private fun shot(name: String, at: String) = captureRoboImage("$dir/$name.png") {
        Box(Modifier.fillMaxSize().background(Color.Black)) { Box(Modifier.fillMaxSize().clip(CircleShape)) { MapPage(t(at)) } }
    }
    @Test fun low() = shot("app_low_1640", "2026-11-27T16:40")
    @Test fun mid() = shot("app_mid_1400", "2026-11-27T14:00")
    @Test fun slack() = shot("app_slack_1700", "2026-11-27T17:00")
    @Test fun high() = shot("app_high_1000", "2026-11-27T10:00")
}
