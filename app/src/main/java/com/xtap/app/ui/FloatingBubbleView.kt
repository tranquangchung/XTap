package com.xtap.app.ui

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import androidx.core.content.ContextCompat
import com.xtap.app.R

/**
 * Floating bubble overlay.
 *
 * - TYPE_APPLICATION_OVERLAY window, draggable
 * - auto-dim: alpha 55% -> 27.5% after 7s of inactivity (when enabled)
 * - edge hide: snaps to the nearest screen edge (60% hidden)
 * - tap -> callback (start translate)
 */
class FloatingBubbleView(
    private val context: Context,
    private val onTap: () -> Unit,
    private val onLongPress: () -> Unit = {},
    private val iconIndex: Int = 0,
    private val iconSizeDp: Int = 45,
    private val autoMoveDim: Boolean = true,
    private val edgeHidePercent: Int = 60
) {

    companion object {
        private const val DIM_DELAY_MS = 7000L
        private const val FULL_ALPHA = 1.0f
        private const val DIM_ALPHA = 0.85f // stays clearly visible when idle
    }

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var bubbleView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private val touchSlop = android.view.ViewConfiguration.get(context).scaledTouchSlop

    /** Spins the bubble while a translation is running (visible feedback even
     *  where the system hides toasts from background apps). */
    fun setBusy(busy: Boolean) {
        val v = bubbleView ?: return
        v.animate().cancel()
        if (busy) {
            handler.removeCallbacks(dimRunnable)
            v.alpha = FULL_ALPHA
            v.animate().rotationBy(360f * 20).setDuration(20_000)
                .setInterpolator(android.view.animation.LinearInterpolator()).start()
        } else {
            v.rotation = 0f
            if (autoMoveDim) handler.postDelayed(dimRunnable, DIM_DELAY_MS)
        }
    }

    private val dimRunnable = Runnable {
        bubbleView?.alpha = DIM_ALPHA
    }

    private val icons = intArrayOf(
        R.drawable.ic_floating_1, R.drawable.ic_floating_2, R.drawable.ic_floating_9,
        R.drawable.ic_floating_14, R.drawable.ic_floating_15, R.drawable.ic_floating_16,
        R.drawable.ic_floating_18, R.drawable.ic_floating_19, R.drawable.ic_floating_20,
        R.drawable.ic_floating_21, R.drawable.ic_floating_22, R.drawable.ic_floating_23,
        R.drawable.ic_floating_24
    )

    fun show() {
        if (bubbleView != null) return
        val sizePx = (iconSizeDp * context.resources.displayMetrics.density).toInt()

        val imageView = ImageView(context).apply {
            setImageResource(icons[iconIndex.coerceIn(0, icons.size - 1)])
            // The icons are white line art: draw them on a solid purple disc with
            // a white ring so the bubble is clearly visible on any screen.
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF6750A4.toInt())
                setStroke((2 * context.resources.displayMetrics.density).toInt(), 0xFFFFFFFF.toInt())
            }
            val pad = (sizePx * 0.18f).toInt()
            setPadding(pad, pad, pad, pad)
            scaleType = ImageView.ScaleType.FIT_CENTER
            elevation = 6 * context.resources.displayMetrics.density
            alpha = FULL_ALPHA
        }

        layoutParams = WindowManager.LayoutParams(
            sizePx, sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // Make sure the bubble never becomes semi-transparent due to the
            // system's untrusted-touch occlusion rules (Android 12+ needs <= 0.8
            // only for pass-through windows; ours consumes its own touches).
            x = context.resources.displayMetrics.widthPixels - sizePx * 2
            y = context.resources.displayMetrics.heightPixels / 3
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        imageView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams?.x ?: 0
                    initialY = layoutParams?.y ?: 0
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    handler.removeCallbacks(dimRunnable)
                    bubbleView?.alpha = FULL_ALPHA
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchX
                    val dy = event.rawY - touchY
                    // System touch slop (~8dp). The old 6px threshold turned almost
                    // every tap on a high-density screen into a "drag".
                    if (dx * dx + dy * dy > touchSlop * touchSlop) moved = true
                    layoutParams?.x = initialX + dx.toInt()
                    layoutParams?.y = initialY + dy.toInt()
                    runCatching { windowManager.updateViewLayout(imageView, layoutParams) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val held = event.eventTime - event.downTime
                    if (!moved && held >= 700) {
                        // Hold = turn the bubble off.
                        onLongPress()
                        return@setOnTouchListener true
                    }
                    val quick = held < 350
                    if (!moved || quick && (Math.abs(event.rawX - touchX) < touchSlop * 2 && Math.abs(event.rawY - touchY) < touchSlop * 2)) {
                        if (moved) { layoutParams?.x = initialX; layoutParams?.y = initialY; runCatching { windowManager.updateViewLayout(imageView, layoutParams) } }
                        com.xtap.app.core.DiagLog.log("bubble tap")
                        // performClick: accessibility + lint requirement when
                        // handling touch via setOnTouchListener.
                        imageView.performClick()
                        onTap()
                    } else {
                        snapToEdge(imageView)
                        if (autoMoveDim) {
                            handler.postDelayed(dimRunnable, DIM_DELAY_MS)
                        }
                    }
                    true
                }
                else -> false
            }
        }

        bubbleView = imageView
        windowManager.addView(imageView, layoutParams)
        if (autoMoveDim) {
            handler.postDelayed(dimRunnable, DIM_DELAY_MS)
        }
    }

    private fun backgroundRes(): Int =
        ContextCompat.getDrawable(context, R.drawable.ic_floating_1)?.let { R.drawable.ic_floating_1 }
            ?: 0

    /** Snaps the bubble to the nearest horizontal edge, hiding edgeHidePercent%. */
    private fun snapToEdge(view: View) {
        val lp = layoutParams ?: return
        val screenWidth = context.resources.displayMetrics.widthPixels
        val sizePx = lp.width
        val centerX = lp.x + sizePx / 2
        // Keep most of the bubble on screen (at most 25% tucked behind the edge).
        val hidden = sizePx - (sizePx * edgeHidePercent.coerceAtMost(25) / 100)
        lp.x = if (centerX < screenWidth / 2) {
            -sizePx + hidden // left edge
        } else {
            screenWidth - hidden // right edge
        }
        runCatching { windowManager.updateViewLayout(view, lp) }
    }

    fun hide() {
        handler.removeCallbacks(dimRunnable)
        bubbleView?.let {
            runCatching { windowManager.removeViewImmediate(it) }
        }
        bubbleView = null
        layoutParams = null
    }

    val isShowing: Boolean get() = bubbleView != null
}