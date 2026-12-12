package com.xtap.app.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.xtap.app.ui.ResultOverlayView
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class OverlayShotTest {
    @Test fun overlayOnPage() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val w = 1179; val h = 2556
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(Color.WHITE)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        val lines = listOf(
            Triple("Coffee prices hit a record high", 90f, 300),
            Triple("Farmers in Vietnam and Brazil say the dry", 52f, 480),
            Triple("season was longer than expected this year.", 52f, 550),
            Triple("Experts expect prices to stay high until", 52f, 720),
            Triple("the next harvest in late spring.", 52f, 790)
        )
        lines.forEach { (t, size, y) -> p.textSize = size; c.drawText(t, 60f, y.toFloat(), p) }
        val v = ResultOverlayView(ctx, onDismiss = {}, onWordTap = {})
        v.blocks = listOf(
            ResultOverlayView.Block("Coffee prices hit a record high", "Giá cà phê lập kỷ lục mới", Rect(60, 225, 1150, 320), listOf(Rect(60, 225, 1150, 320))),
            ResultOverlayView.Block("Farmers…", "Nông dân ở Việt Nam và Brazil cho biết mùa khô năm nay kéo dài hơn dự kiến.", Rect(60, 440, 1120, 565), listOf(Rect(60, 440, 1120, 500), Rect(60, 505, 1120, 565))),
            ResultOverlayView.Block("Experts…", "Các chuyên gia cho rằng giá sẽ còn cao cho tới vụ thu hoạch cuối mùa xuân.", Rect(60, 680, 1060, 805), listOf(Rect(60, 680, 1060, 740), Rect(60, 745, 1060, 805)))
        )
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        v.draw(c)
        val out = System.getProperty("shots.dir") ?: "build/shots"
        File(out).mkdirs()
        val crop = Bitmap.createBitmap(bmp, 0, 150, w, 750)
        File("$out/overlay.png").outputStream().use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
