package com.xtap.app.ui

import android.content.Context
import android.graphics.Canvas
import android.text.StaticLayout
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View

/**
 * Result overlay: draws translated text at the original block positions
 *
 * Shows a small loading state first, then fills in results as they arrive.
 */
class ResultOverlayView(
    context: Context,
    private val onDismiss: () -> Unit,
    private val onWordTap: ((String) -> Unit)? = null
) : View(context) {

    companion object {
        private const val BG_ALPHA_DEFAULT = 236
        private const val PADDING_DP = 6
        private const val TEXT_SIZE_DP = 14f
        private const val STROKE_WIDTH_DP = 1f

        /** Shared parsed Typefaces (createFromAsset is a disk read). */
        private val fontCache = mutableMapOf<String, Typeface>()
    }

    data class Block(
        val original: String,
        val translated: String,
        val boundingBox: Rect?,
        val lineBoundingBoxes: List<Rect?>
    ) {
        val lineCount: Int get() = lineBoundingBoxes.count { it != null }
    }

    var blocks: List<Block> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    var loading: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var bgAlpha: Int = BG_ALPHA_DEFAULT
    var strokeEnabled: Boolean = true
    var fontName: String = "Roboto-Medium"
    var uppercase: Boolean = true
    var centerText: Boolean = true
    var customBgColor: String = "#000000"
    var customTextColor: String = "#FFFFFF"

    private val density = context.resources.displayMetrics.density
    private val paddingPx = (PADDING_DP * density).toInt()
    private val textSizePx = TEXT_SIZE_DP * density
    private val strokeWidthPx = STROKE_WIDTH_DP * density

    // Reused across draws: avoid per-frame RectF allocation (lint DrawAllocation).
    private val rectF = RectF()

    /** Block boxes for tap hit-testing (word -> dictionary card). */
    private val blockRects = ArrayList<RectF>()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(customBgColor)
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(customTextColor)
        style = Paint.Style.STROKE
        strokeWidth = strokeWidthPx
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(customTextColor)
        textSize = textSizePx
        typeface = loadFont()
    }
    private val loadingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(customTextColor)
        textSize = textSizePx * 1.2f
        typeface = Typeface.DEFAULT_BOLD
    }

    private fun loadFont(): Typeface {
        // Cache per font name: createFromAsset is a disk read + parse; the
        // overlay is recreated on every translate but the font file is the
        // same, so keep one Typeface per name (also lowers RAM: the parsed
        // font is shared process-wide).
        return fontCache.getOrPut(fontName) {
            try {
                Typeface.createFromAsset(context.assets, "fonts/$fontName.ttf")
            } catch (_: Exception) {
                Typeface.DEFAULT
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (loading && blocks.isEmpty()) {
            // Small loading state: centered label
            val text = "Đang dịch…"
            val tw = loadingPaint.measureText(text)
            val x = (width - tw) / 2
            val y = height / 2f
            canvas.drawText(text, x, y, loadingPaint)
            return
        }

        // Boxes are in SCREEN coordinates; this window may start below the
        // status bar, so shift by the view's own position on screen.
        getLocationOnScreen(loc)
        canvas.save()
        canvas.translate(-loc[0].toFloat(), -loc[1].toFloat())
        blockRects.clear()
        for (block in blocks) {
            val box = block.boundingBox ?: continue
            val text = block.translated.trim()
            if (text.isEmpty()) continue
            val pad = 3 * density
            val boxW = (box.width() + 2 * pad).coerceAtLeast(40 * density)
            // Fit: start near the original line height, shrink until it fits
            // the original box (never below 9sp); if still too tall, grow down.
            val lineH = block.lineCount.takeIf { it > 0 }?.let { box.height().toFloat() / it } ?: box.height().toFloat()
            var size = (lineH * 0.72f).coerceIn(10 * density, 22 * density)
            var layout: StaticLayout
            while (true) {
                cardText.textSize = size
                layout = StaticLayout.Builder.obtain(text, 0, text.length, cardText, (boxW - 2 * pad).toInt().coerceAtLeast(1))
                    .setLineSpacing(0f, 1.0f).setIncludePad(false).build()
                if (layout.height <= box.height() + 2 * pad || size <= 9 * density) break
                size -= 1 * density
            }
            val h = maxOf(box.height() + 2 * pad, layout.height + 2 * pad)
            val rect = RectF(box.left - pad, box.top - pad, box.left - pad + boxW, box.top - pad + h)
            canvas.drawRoundRect(rect, 6 * density, 6 * density, cardBg)
            canvas.drawRoundRect(rect, 6 * density, 6 * density, cardEdge)
            canvas.save()
            canvas.translate(rect.left + pad, rect.top + pad)
            layout.draw(canvas)
            canvas.restore()
            blockRects.add(RectF(rect).apply { offset(-loc[0].toFloat(), -loc[1].toFloat()) })
        }
        canvas.restore()
    }

    private val loc = IntArray(2)
    private val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 253, 240); style = Paint.Style.FILL }
    private val cardEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(90, 0, 0, 0); style = Paint.Style.STROKE; strokeWidth = 1 * context.resources.displayMetrics.density
    }
    private val cardText = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(20, 20, 24)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            // Tap inside a block -> dictionary lookup for that block's text.
            val hit = blockRects.firstOrNull { it.contains(event.x, event.y) }
            if (hit != null && onWordTap != null) {
                val idx = blockRects.indexOf(hit)
                val block = blocks.getOrNull(idx)
                if (block != null) {
                    val word = block.translated.trim()
                    if (word.isNotEmpty()) {
                        onWordTap.invoke(word)
                        return true
                    }
                }
            }
            performClick()
            onDismiss()
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}