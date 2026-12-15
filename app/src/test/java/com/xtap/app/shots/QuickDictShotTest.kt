package com.xtap.app.shots

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.xtap.app.ui.QuickDictBox
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the quick-lookup box (light + dark) with a sample result over a fake
 * news page, at the same position the overlay service uses (y = 64dp, 6dp side
 * margin). PNGs go to System.getProperty("shots.dir") ?: "build/shots".
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class QuickDictShotTest {

    private fun shot(dark: Boolean, outName: String) {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val w = 1179; val h = 2556
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        // Fake news page the box floats over.
        c.drawColor(if (dark) Color.rgb(23, 25, 29) else Color.rgb(247, 245, 241))
        val textColor = if (dark) Color.rgb(210, 214, 220) else Color.rgb(30, 32, 36)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor }
        val lines = listOf(
            Triple("Oil prices climb as shipping lane tensions grow", 84f, 96),
            Triple("Markets reacted calmly to the news, analysts", 52f, 500),
            Triple("said, expecting the spike to stay below last", 52f, 570),
            Triple("year's peak. A ubiquitous phrase in every report", 52f, 640),
            Triple("this week was \"cautious optimism\".", 52f, 710),
            Triple("Meanwhile, farmers in the Mekong Delta face", 52f, 900),
            Triple("their driest season in a decade.", 52f, 970)
        )
        lines.forEach { (t, size, y) ->
            p.textSize = size
            c.drawText(t, 60f, y.toFloat(), p)
        }

        // The box, where the service puts it: bottom of the screen, 16dp up.
        val box = QuickDictBox(ctx, dark)
        box.showResult(
            "ubiquitous", "phổ biến khắp nơi, có mặt ở khắp mọi nơi",
            "English → Tiếng Việt", "juˈbɪkwɪtəs"
        )
        val margin = box.dp(6)
        val boxW = w - 2 * margin
        box.view.measure(
            View.MeasureSpec.makeMeasureSpec(boxW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val boxH = box.view.measuredHeight
        val top = h - box.dp(16) - boxH
        box.view.layout(0, 0, boxW, boxH)
        c.save(); c.translate(margin.toFloat(), top.toFloat()); box.view.draw(c); c.restore()

        // Keep the shot around the box: full width, bottom of the screen.
        val cropTop = maxOf(0, top - box.dp(120))
        val crop = Bitmap.createBitmap(bmp, 0, cropTop, w, h - cropTop)
        val dir = System.getProperty("shots.dir") ?: "build/shots"
        File(dir).mkdirs()
        File("$dir/$outName").outputStream().use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun quickDictLight() = shot(dark = false, outName = "quick-dict.png")

    @Test fun quickDictDark() = shot(dark = true, outName = "quick-dict-dark.png")
}