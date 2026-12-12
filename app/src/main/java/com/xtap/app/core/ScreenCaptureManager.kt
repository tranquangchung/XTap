package com.xtap.app.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * Screen capture manager.
 *
 * Reuses a single ImageReader + VirtualDisplay across taps and downscales the captured frame to ~1080px on the long edge
 * before OCR (speed requirement).
 */
class ScreenCaptureManager(private val context: Context) {

    companion object {
        /** Target long edge in px after downscale (keep text legible). */
        const val TARGET_LONG_EDGE = 1080
        const val MIN_CROP_PX = 8
    }

    @Volatile private var mediaProjection: MediaProjection? = null
    @Volatile private var imageReader: ImageReader? = null
    @Volatile private var virtualDisplay: android.hardware.display.VirtualDisplay? = null
    @Volatile private var screenWidth = 0
    @Volatile private var screenHeight = 0
    @Volatile private var screenDensity = 0

    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    /** Initializes (or re-initializes on config change) the capture pipeline. */
    fun init(projection: MediaProjection) {
        release()
        mediaProjection = projection

        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        screenWidth = metrics.widthPixels
        screenHeight = metrics.heightPixels
        screenDensity = metrics.densityDpi

        val thread = HandlerThread("ScreenCapture").also { it.start() }
        handlerThread = thread
        handler = Handler(thread.looper)

        val reader = ImageReader.newInstance(
            screenWidth, screenHeight,
            android.graphics.PixelFormat.RGBA_8888, 3
        )
        imageReader = reader
        // A mirrored display only produces a frame when the screen changes, so
        // acquireLatestImage() at tap time is often null on a still screen
        // ("Capture failed"). Keep the newest frame instead.
        reader.setOnImageAvailableListener({ r ->
            val img = runCatching { r.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            synchronized(frameLock) { latestFrame?.close(); latestFrame = img }
        }, handler)

        // Android 14+: a callback must be registered before createVirtualDisplay.
        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { release() }
        }, handler)

        virtualDisplay = projection.createVirtualDisplay(
            "screencap",
            screenWidth, screenHeight, screenDensity,
            android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface, null, handler
        )
    }

    /**
     * Captures the current screen.
     * [cropRect] optional region in screen coordinates; null = full screen.
     * Returns a downscaled bitmap (long edge <= [TARGET_LONG_EDGE]).
     */
    suspend fun capture(cropRect: Rect? = null): Bitmap? = withContext(Dispatchers.IO) {
        if (imageReader == null) return@withContext null
        // Wait briefly for the first frame right after the projection starts.
        var waited = 0
        while (synchronized(frameLock) { latestFrame == null } && waited < 1500) {
            kotlinx.coroutines.delay(50); waited += 50
        }
        synchronized(frameLock) {
            val image = latestFrame ?: return@withContext null
            frameToBitmap(image)
        }?.let { full -> postProcess(full, cropRect) }
    }

    private val frameLock = Any()
    private var latestFrame: android.media.Image? = null

    /** Copies [image] into a bitmap without closing it (it stays the latest frame). */
    private fun frameToBitmap(image: android.media.Image): Bitmap? = runCatching {
        val plane = image.planes[0]
        val buffer = plane.buffer.also { it.rewind() }
        val pixelStride = plane.pixelStride
        val rowPadding = plane.rowStride - pixelStride * image.width
        val full = Bitmap.createBitmap(image.width + rowPadding / pixelStride, image.height, Bitmap.Config.ARGB_8888)
        full.copyPixelsFromBuffer(buffer)
        if (rowPadding > 0) Bitmap.createBitmap(full, 0, 0, image.width, image.height).also { full.recycle() } else full
    }.getOrNull()

    /** How the last captured bitmap maps back to screen pixels:
     *  screen = offset + bitmap / scale. */
    @Volatile var lastScale: Float = 1f; private set
    @Volatile var lastOffsetX: Int = 0; private set
    @Volatile var lastOffsetY: Int = 0; private set

    /** Maps a rect from the last captured bitmap to screen coordinates. */
    fun toScreen(r: Rect?): Rect? = r?.let {
        val s = lastScale
        Rect(
            lastOffsetX + (it.left / s).toInt(), lastOffsetY + (it.top / s).toInt(),
            lastOffsetX + (it.right / s).toInt(), lastOffsetY + (it.bottom / s).toInt()
        )
    }

    private fun postProcess(cropped: Bitmap, cropRect: Rect?): Bitmap? {
        run {
            // Apply user crop region (screen coords -> bitmap coords)
            val result = if (cropRect != null) {
                val r = Rect(
                    max(0, cropRect.left),
                    max(0, cropRect.top),
                    min(cropped.width, cropRect.right),
                    min(cropped.height, cropRect.bottom)
                )
                if (r.width() < MIN_CROP_PX || r.height() < MIN_CROP_PX) {
                    cropped.recycle()
                    return null
                }
                Bitmap.createBitmap(cropped, r.left, r.top, r.width(), r.height()).also { cropped.recycle() }
            } else {
                cropped
            }

            lastOffsetX = if (cropRect != null) max(0, cropRect.left) else 0
            lastOffsetY = if (cropRect != null) max(0, cropRect.top) else 0
            val srcW = result.width
            // Downscale for speed
            val downscaled = downscale(result)
            lastScale = downscaled.width.toFloat() / srcW
            if (downscaled !== result) result.recycle()
            return downscaled
        }
    }

    /** Downscales so the long edge is <= TARGET_LONG_EDGE, keeping aspect. */
    private fun downscale(bitmap: Bitmap): Bitmap {
        val longEdge = max(bitmap.width, bitmap.height)
        if (longEdge <= TARGET_LONG_EDGE) return bitmap
        val scale = TARGET_LONG_EDGE.toFloat() / longEdge
        val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    fun release() {
        synchronized(frameLock) { runCatching { latestFrame?.close() }; latestFrame = null }
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        val mp = mediaProjection
        mediaProjection = null // before stop(): onStop() calls release() again
        runCatching { mp?.stop() }
        handlerThread?.quitSafely()
        handlerThread = null
        handler = null
    }

    val isReady: Boolean get() = virtualDisplay != null && imageReader != null
}