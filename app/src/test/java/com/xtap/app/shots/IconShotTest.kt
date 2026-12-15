package com.xtap.app.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.xtap.app.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class IconShotTest {
    @Test fun icon() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val n = 432
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        // launcher mask: circle of the inner 72/108
        val r = n * 36f / 108f * 1.0f
        c.clipPath(Path().apply { addCircle(n / 2f, n / 2f, n * 0.5f * (72f / 108f) / (72f / 108f) * 0.5f * 1.48f, Path.Direction.CW) })
        for (id in listOf(R.drawable.ic_xt_background, R.drawable.ic_xt_foreground)) {
            ContextCompat.getDrawable(ctx, id)!!.apply { setBounds(0, 0, n, n); draw(c) }
        }
        val out = (System.getProperty("shots.dir") ?: "build/shots"); File(out).mkdirs()
        File("$out/icon.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun bubble() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val n = 192
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        ContextCompat.getDrawable(ctx, R.drawable.ic_xt_bubble)!!.apply { setBounds(0, 0, n, n); draw(Canvas(bmp)) }
        val out = (System.getProperty("shots.dir") ?: "build/shots"); File(out).mkdirs()
        File("$out/bubble.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Quick search bubble icon: same family as [bubble], magnifying glass. */
    @Test fun qsBubble() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val n = 192
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        ContextCompat.getDrawable(ctx, R.drawable.ic_qs_bubble)!!.apply { setBounds(0, 0, n, n); draw(Canvas(bmp)) }
        val out = (System.getProperty("shots.dir") ?: "build/shots"); File(out).mkdirs()
        File("$out/qs-bubble.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
