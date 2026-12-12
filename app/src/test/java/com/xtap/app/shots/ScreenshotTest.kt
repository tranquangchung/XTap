package com.xtap.app.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.xtap.app.XTapApp
import com.xtap.app.ui.screens.HomeScreen
import com.xtap.app.ui.screens.SettingsScreen
import com.xtap.app.ui.theme.XTapTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val out = (System.getProperty("shots.dir") ?: "build/shots")
    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        rule.setContent { XTapTheme(if (dark) "dark" else "light") { Surface { content() } } }
        rule.waitForIdle()
        Thread.sleep(300); rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { v.draw(Canvas(bmp)) }
        File(out).mkdirs()
        File("$out/tap_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private val container get() = (ApplicationProvider.getApplicationContext<XTapApp>()).container
    @Test fun home() = shot("3_home") { HomeScreen(container, {}, {}) }
    @Test fun homeDark() = shot("4_home_dark", dark = true) { HomeScreen(container, {}, {}) }
    @Test fun settings() = shot("5_settings") { SettingsScreen(container, {}) }
}
