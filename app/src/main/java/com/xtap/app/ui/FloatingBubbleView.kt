package com.xtap.app.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import com.xtap.app.R
import kotlin.math.cos
import kotlin.math.sin

/**
 * Floating bubble overlay.
 *
 * - TYPE_APPLICATION_OVERLAY window, draggable
 * - auto-dim after 7s of inactivity (when enabled)
 * - edge hide: snaps to the nearest screen edge
 * - tap -> callback (start translate)
 * - hold ~2s -> the bubble swells, shakes, then pops -> onLongPress (app off).
 *   Letting go before the pop cancels.
 */
class FloatingBubbleView(
    private val context: Context,
    private val onTap: () -> Unit,
    private val onLongPress: () -> Unit = {},
    private val iconIndex: Int = 0,
    private val iconSizeDp: Int = 45,
    private val autoMoveDim: Boolean = true,
    private val edgeHidePercent: Int = 60,
    private val iconRes: Int = R.drawable.ic_xt_bubble,
    private val startYFraction: Float = 1f / 3
) {

    companion object {
        private const val DIM_DELAY_MS = 7000L
        private const val FULL_ALPHA = 1.0f
        private const val DIM_ALPHA = 0.85f // stays clearly visible when idle

        /** Finger still this long before the bubble starts to swell. */
        private const val HOLD_START_MS = 300L
        /** Swell time; HOLD_START_MS + SWELL_MS ≈ 2s until the pop. */
        private const val SWELL_MS = 1700L
        private const val SWELL_SCALE = 1.6f
        private const val POP_MS = 450L
        /** Window grows to this multiple of the bubble while holding, so the
         *  swell and the burst are not clipped. */
        private const val STAGE = 3
    }

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var bubbleView: View? = null
    private var icon: ImageView? = null
    private var burst: BurstView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var sizePx = 0

    private val touchSlop = android.view.ViewConfiguration.get(context).scaledTouchSlop

    private var staged = false
    private var swell: ValueAnimator? = null
    private var popping = false

    /** Spins the bubble while a translation is running (visible feedback even
     *  where the system hides toasts from background apps). */
    fun setBusy(busy: Boolean) {
        val v = icon ?: return
        if (popping) return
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
        icon?.alpha = DIM_ALPHA
    }

    private val holdRunnable = Runnable { startSwell() }

    fun show() {
        if (bubbleView != null) return
        sizePx = (iconSizeDp * context.resources.displayMetrics.density).toInt()

        val imageView = ImageView(context).apply {
            // Logo family: teal disc, white rim, white glyph. Self-contained,
            // so it shows on any screen.
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.FIT_CENTER
            elevation = 6 * context.resources.displayMetrics.density
            alpha = FULL_ALPHA
        }
        val burstView = BurstView(context)
        val root = FrameLayout(context).apply {
            clipChildren = false
            addView(burstView, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            addView(imageView, FrameLayout.LayoutParams(sizePx, sizePx, Gravity.CENTER))
        }

        layoutParams = WindowManager.LayoutParams(
            sizePx, sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = context.resources.displayMetrics.widthPixels - sizePx * 2
            y = (context.resources.displayMetrics.heightPixels * startYFraction).toInt()
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        imageView.setOnTouchListener { _, event ->
            if (popping) return@setOnTouchListener true
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams?.x ?: 0
                    initialY = layoutParams?.y ?: 0
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    handler.removeCallbacks(dimRunnable)
                    imageView.alpha = FULL_ALPHA
                    handler.postDelayed(holdRunnable, HOLD_START_MS)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchX
                    val dy = event.rawY - touchY
                    // System touch slop (~8dp). The old 6px threshold turned almost
                    // every tap on a high-density screen into a "drag".
                    if (!moved && dx * dx + dy * dy > touchSlop * touchSlop) {
                        moved = true
                        cancelHold()
                    }
                    if (moved) {
                        layoutParams?.x = initialX + dx.toInt()
                        layoutParams?.y = initialY + dy.toInt()
                        runCatching { windowManager.updateViewLayout(root, layoutParams) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val held = event.eventTime - event.downTime
                    val wasHolding = staged
                    cancelHold()
                    if (!moved && (wasHolding || held >= HOLD_START_MS)) {
                        // Let go before the pop: nothing happens.
                        restartDim()
                        return@setOnTouchListener true
                    }
                    if (!moved) {
                        com.xtap.app.core.DiagLog.log("bubble tap")
                        // performClick: accessibility + lint requirement when
                        // handling touch via setOnTouchListener.
                        imageView.performClick()
                        onTap()
                    } else {
                        snapToEdge(root)
                        restartDim()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    cancelHold()
                    restartDim()
                    true
                }
                else -> false
            }
        }

        bubbleView = root
        icon = imageView
        burst = burstView
        windowManager.addView(root, layoutParams)
        restartDim()
    }

    private fun restartDim() {
        handler.removeCallbacks(dimRunnable)
        if (autoMoveDim) handler.postDelayed(dimRunnable, DIM_DELAY_MS)
    }

    /** Grows the window around the bubble (bubble stays put on screen). */
    private fun stage(on: Boolean) {
        val lp = layoutParams ?: return
        val root = bubbleView ?: return
        if (staged == on) return
        val pad = sizePx * (STAGE - 1) / 2
        if (on) {
            lp.width = sizePx * STAGE; lp.height = sizePx * STAGE
            lp.x -= pad; lp.y -= pad
        } else {
            lp.width = sizePx; lp.height = sizePx
            lp.x += pad; lp.y += pad
        }
        staged = on
        runCatching { windowManager.updateViewLayout(root, lp) }
    }

    private fun startSwell() {
        val v = icon ?: return
        v.animate().cancel()
        v.rotation = 0f
        stage(true)
        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        swell = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SWELL_MS
            interpolator = AccelerateInterpolator(1.4f)
            addUpdateListener {
                val t = it.animatedValue as Float
                val s = 1f + (SWELL_SCALE - 1f) * t
                v.scaleX = s; v.scaleY = s
                // Trembles harder as it is about to burst.
                v.rotation = if (t > 0.45f) sin(t * 90f) * 10f * (t - 0.45f) / 0.55f else 0f
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) { cancelled = true }
                override fun onAnimationEnd(animation: Animator) {
                    if (!cancelled) pop()
                }
            })
            start()
        }
    }

    private fun cancelHold() {
        handler.removeCallbacks(holdRunnable)
        val s = swell
        swell = null
        if (s != null) s.cancel()
        if (popping) return
        icon?.apply {
            animate().cancel()
            rotation = 0f
            animate().scaleX(1f).scaleY(1f).setDuration(150).start()
        }
        stage(false)
    }

    /** Pops the bubble (same burst as hold-to-close), then runs [onDone].
     *  Used when the app is turned off from elsewhere (Home button, notification). */
    fun popAndHide(onDone: () -> Unit) {
        if (icon == null) { onDone(); return }
        if (popping) return
        handler.removeCallbacks(holdRunnable)
        swell?.cancel()
        swell = null
        icon?.animate()?.cancel()
        icon?.rotation = 0f
        icon?.alpha = FULL_ALPHA
        stage(true)
        pop(onDone)
    }

    private fun pop(onDone: () -> Unit = onLongPress) {
        val v = icon ?: return
        popping = true
        swell = null
        v.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        com.xtap.app.core.DiagLog.log("bubble popped -> off")
        v.animate().scaleX(SWELL_SCALE * 1.5f).scaleY(SWELL_SCALE * 1.5f).alpha(0f)
            .setDuration(160).setInterpolator(DecelerateInterpolator()).start()
        burst?.play(sizePx, POP_MS) {
            hide()
            onDone()
        }
    }

    /** Snaps the bubble to the nearest horizontal edge. */
    private fun snapToEdge(view: View) {
        val lp = layoutParams ?: return
        val screenWidth = context.resources.displayMetrics.widthPixels
        val size = lp.width
        val centerX = lp.x + size / 2
        // Keep most of the bubble on screen (at most 25% tucked behind the edge).
        val hidden = size - (size * edgeHidePercent.coerceAtMost(25) / 100)
        lp.x = if (centerX < screenWidth / 2) {
            -size + hidden // left edge
        } else {
            screenWidth - hidden // right edge
        }
        runCatching { windowManager.updateViewLayout(view, lp) }
    }

    fun hide() {
        handler.removeCallbacks(dimRunnable)
        handler.removeCallbacks(holdRunnable)
        swell?.cancel()
        swell = null
        burst?.stop()
        bubbleView?.let {
            runCatching { windowManager.removeViewImmediate(it) }
        }
        bubbleView = null
        icon = null
        burst = null
        layoutParams = null
        staged = false
    }

    val isShowing: Boolean get() = bubbleView != null

    /** Ring + droplets flying out from the centre, in the logo colours. */
    private class BurstView(context: Context) : View(context) {
        private val colors = intArrayOf(
            0xFF16D2C4.toInt(), 0xFF0A5FA8.toInt(), 0xFFFFB020.toInt(), 0xFFFFFFFF.toInt()
        )
        private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val count = 14
        private val angles = FloatArray(count) { i -> (i * 2 * Math.PI / count).toFloat() + (i % 3) * 0.12f }
        private val speeds = FloatArray(count) { i -> 0.75f + (i * 37 % 10) / 30f }
        private var progress = -1f
        private var bubbleSize = 0
        private var anim: ValueAnimator? = null

        fun play(size: Int, durationMs: Long, onEnd: () -> Unit) {
            bubbleSize = size
            anim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = durationMs
                interpolator = DecelerateInterpolator(1.6f)
                addUpdateListener { progress = it.animatedValue as Float; invalidate() }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        progress = -1f
                        onEnd()
                    }
                })
                start()
            }
        }

        fun stop() {
            anim?.removeAllListeners()
            anim?.cancel()
            anim = null
            progress = -1f
        }

        override fun onDraw(canvas: Canvas) {
            val p = progress
            if (p < 0f || bubbleSize == 0) return
            val cx = width / 2f
            val cy = height / 2f
            val maxR = minOf(width, height) / 2f
            val fade = ((1f - p) * 255).toInt().coerceIn(0, 255)

            // Shock ring.
            ring.color = 0xFF16D2C4.toInt()
            ring.alpha = fade
            ring.strokeWidth = bubbleSize * 0.12f * (1f - p) + 1f
            canvas.drawCircle(cx, cy, bubbleSize * 0.5f + (maxR - bubbleSize * 0.5f) * p, ring)

            // Droplets.
            val r0 = bubbleSize * 0.45f
            for (i in 0 until count) {
                val d = r0 + (maxR * 0.95f - r0) * p * speeds[i].coerceAtMost(1f)
                val x = cx + cos(angles[i]) * d
                val y = cy + sin(angles[i]) * d
                dot.color = colors[i % colors.size]
                dot.alpha = fade
                canvas.drawCircle(x, y, bubbleSize * (0.11f - 0.07f * p), dot)
            }
        }
    }
}
