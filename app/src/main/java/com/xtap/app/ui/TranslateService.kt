package com.xtap.app.ui

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.xtap.app.AppContainer
import com.xtap.app.R
import com.xtap.app.XTapApp
import com.xtap.app.core.PipelineResult
import com.xtap.app.core.TranslateOrchestrator
import com.xtap.app.data.HistoryEntry
import com.xtap.app.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service that owns the translate pipeline:
 * - shows the floating bubble (overlay)
 * - on bubble tap: captures screen -> OCR -> translate -> result overlay
 * - notification with Settings / Close actions
 */
class TranslateService : LifecycleService() {

    companion object {
        const val CHANNEL_ID = "channel_v3"
        const val NOTIFICATION_ID = 1122
        const val ACTION_START = "com.xtap.app.START"
        const val ACTION_STOP = "com.xtap.app.STOP"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"

        private val _running = kotlinx.coroutines.flow.MutableStateFlow(false)
        /** Observable on/off state for the Home Start/Stop button. */
        val running: kotlinx.coroutines.flow.StateFlow<Boolean> = _running

        var isRunning: Boolean
            get() = _running.value
            private set(v) { _running.value = v }

        fun startWithProjection(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, TranslateService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, TranslateService::class.java).apply {
                action = ACTION_STOP
            })
        }
    }

    private lateinit var container: AppContainer
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var orchestrator: TranslateOrchestrator

    private var bubble: FloatingBubbleView? = null
    private var resultOverlay: ResultOverlayView? = null
    private var windowManager: WindowManager? = null

    override fun onCreate() {
        super.onCreate()
        container = (application as XTapApp).container
        settingsRepository = container.settingsRepository
        orchestrator = container.translateOrchestrator
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        // Android 14+: a service started with startForegroundService() MUST call
        // startForeground() within ~5s from EVERY start (including a system
        // restart with a null intent), otherwise the app is killed/ANR'd.
        ensureForeground()
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
                @Suppress("DEPRECATION")
                val data: Intent? =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                    } else {
                        intent.getParcelableExtra(EXTRA_RESULT_DATA)
                    }
                if (data != null) {
                    startProjectionAndShow(resultCode, data)
                } else {
                    // No projection data (e.g. stale restart): nothing to do.
                    stopSelf()
                }
            }
            ACTION_STOP -> {
                // Same burst as hold-to-close, then stop (safety net if the
                // animation never ends).
                val b = bubble
                if (b != null && b.isShowing) {
                    android.os.Handler(mainLooper).postDelayed({ stopSelf() }, 1500)
                    b.popAndHide { stopSelf() }
                } else stopSelf()
            }
            // null intent (system restart): stay in foreground without a
            // projection; the bubble is only shown after a real START.
        }
        return START_NOT_STICKY
    }

    /**
     * Idempotent: promotes the service to foreground with the
     * mediaProjection type. On Android 14+ the FGS must already be running
     * BEFORE getMediaProjection() is called, so this runs first.
     */
    private fun ensureForeground() {
        if (foregroundStarted) return
        val notification = buildNotification()
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        )
        foregroundStarted = true
    }

    private var foregroundStarted = false

    private fun startProjectionAndShow(resultCode: Int, data: Intent) {
        // ensureForeground() already ran in onStartCommand (Android 14+ order
        // requirement: FGS mediaProjection running BEFORE getMediaProjection).
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as android.media.projection.MediaProjectionManager
        val projection = runCatching { manager.getMediaProjection(resultCode, data) }
            .onFailure { com.xtap.app.core.DiagLog.log("getMediaProjection failed: $it") }.getOrNull()
        com.xtap.app.core.DiagLog.log("start: projection=${projection != null} overlay=${android.provider.Settings.canDrawOverlays(this)} sdk=${Build.VERSION.SDK_INT} ${Build.MANUFACTURER} ${Build.MODEL}")
        if (projection == null) {
            stopSelf()
            return
        }

        val ok = runCatching { container.screenCaptureManager.init(projection) }
        if (ok.isFailure) {
            com.xtap.app.core.DiagLog.log("capture init failed: ${ok.exceptionOrNull()}")
            Toast.makeText(this, "Không khởi động được chụp màn hình", Toast.LENGTH_LONG).show()
            stopSelf()
            return
        }
        // Pressing Start again must not stack a second bubble / collector.
        resultJob?.cancel()
        dismissResult()
        showBubble()
        isRunning = true

        // Observe pipeline results and show overlay
        resultJob = lifecycleScope.launch {
            orchestrator.result.collect { result ->
                when (result) {
                    // blockCount 0 = still capturing: showing the full-screen
                    // overlay now would be captured instead of the app below.
                    is PipelineResult.Loading -> if (result.blockCount > 0) showResultOverlay(isLoading = true, blocks = emptyList())
                    is PipelineResult.Success -> {
                        bubble?.setBusy(false)
                        showResultOverlay(
                            isLoading = false,
                            blocks = result.blocks.map {
                                ResultOverlayView.Block(
                                    original = it.original,
                                    translated = it.translated,
                                    boundingBox = it.boundingBox,
                                    lineBoundingBoxes = it.lineBoundingBoxes
                                )
                            }
                        )
                        showLangBar(result.detectedLanguage)
                        // Save to history
                        val settings = settingsRepository.settingsFlow.first()
                        val sourceText = result.blocks.joinToString("\n") { it.original }
                        val translatedText = result.blocks.joinToString("\n") { it.translated }
                        container.historyRepository.add(
                            HistoryEntry(
                                id = System.currentTimeMillis(),
                                sourceText = sourceText,
                                translatedText = translatedText,
                                from = settings.sourceLanguage,
                                to = settings.targetLanguage,
                                engine = result.engine,
                                timestamp = System.currentTimeMillis()
                            )
                        )
                    }
                    is PipelineResult.Error -> {
                        if (result.message.isBlank()) return@collect // initial state, not a failure
                        bubble?.setBusy(false)
                        // Show the error to the user (toast) instead of an
                        // empty full-screen overlay; dismiss any stale overlay.
                        dismissResult()
                        com.xtap.app.core.DiagLog.log("result error: ${result.message}")
                        val msg = result.message
                        showBanner(msg, 3500)
                    }
                }
            }
        }
    }

    private var resultJob: kotlinx.coroutines.Job? = null
    private var banner: android.widget.TextView? = null
    private val bannerHide = Runnable { banner?.let { runCatching { windowManager?.removeViewImmediate(it) } }; banner = null }

    /** Short message drawn in our own overlay (toasts from background apps are
     *  hidden on some phones, e.g. MIUI). Not touchable. */
    private fun showBanner(text: String, ms: Long) {
        val h = android.os.Handler(android.os.Looper.getMainLooper())
        h.removeCallbacks(bannerHide); bannerHide.run()
        val d = resources.displayMetrics.density
        val tv = android.widget.TextView(this).apply {
            this.text = text
            setTextColor(0xFFFFFFFF.toInt()); textSize = 15f
            setPadding((16 * d).toInt(), (10 * d).toInt(), (16 * d).toInt(), (10 * d).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 22 * d; setColor(0xE6313033.toInt())
            }
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL; y = (90 * d).toInt() }
        if (runCatching { windowManager?.addView(tv, lp) }.isSuccess) {
            banner = tv; h.postDelayed(bannerHide, ms)
        } else Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }

    private fun showBubble() {
        bubble?.hide()
        bubble = null
        lifecycleScope.launch {
            bubble?.hide()
            val settings = settingsRepository.settingsFlow.first()
            bubble = FloatingBubbleView(
                context = this@TranslateService,
                onLongPress = {
                    showBanner("Đã tắt XTap", 2000)
                    stopSelf()
                },
                onTap = {
                    // Tap: run the pipeline (full screen or crop based on settings)
                    bubble?.setBusy(true)
                    showBanner("Đang dịch…", 1500)
                    orchestrator.run(cropRect = null)
                },
                iconIndex = settings.iconIndex,
                iconSizeDp = settings.iconSize,
                autoMoveDim = settings.autoMoveDim,
                edgeHidePercent = settings.iconEdgeHide
            ).also {
                runCatching { it.show() }.onFailure { e ->
                    com.xtap.app.core.DiagLog.log("bubble addView failed: $e")
                    Toast.makeText(this@TranslateService, "Không hiện được bong bóng: chưa có quyền hiển thị trên ứng dụng khác", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun showResultOverlay(isLoading: Boolean, blocks: List<ResultOverlayView.Block>) {
        if (resultOverlay == null) {
            resultOverlay = ResultOverlayView(this, onDismiss = {
                dismissResult()
            }).also { view ->
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = android.view.Gravity.TOP or android.view.Gravity.START
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                windowManager?.addView(view, params)
            }
        }
        resultOverlay?.apply {
            loading = isLoading
            this.blocks = blocks
        }
    }

    private fun dismissResult() {
        resultOverlay?.let {
            windowManager?.removeViewImmediate(it)
        }
        resultOverlay = null
        langBar?.let { runCatching { windowManager?.removeViewImmediate(it) } }
        langBar = null
    }

    // ------------------------------------------------------------------
    // Language bar above the translation: pick another target language and
    // the screen is translated again (overlay removed first so the capture
    // shows the app underneath, not our own cards).
    private var langBar: android.view.View? = null
    private val quickTargets = listOf(
        "Vietnamese" to "Tiếng Việt", "English" to "English", "Chinese - Simplified" to "中文",
        "Japanese" to "日本語", "Korean" to "한국어", "French" to "Français",
        "German" to "Deutsch", "Spanish" to "Español", "Thai" to "ไทย", "Russian" to "Русский"
    )

    /** [detected]: language found by Language ID when the source is "Auto". */
    private fun showLangBar(detected: String? = null) {
        lifecycleScope.launch {
            val settings = settingsRepository.settingsFlow.first()
            langBar?.let { runCatching { windowManager?.removeViewImmediate(it) } }
            val d = resources.displayMetrics.density
            val row = android.widget.LinearLayout(this@TranslateService).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                setPadding((8 * d).toInt(), (6 * d).toInt(), (8 * d).toInt(), (6 * d).toInt())
            }
            fun chip(text: String, on: Boolean, enabled: Boolean = true, click: (() -> Unit)? = null) =
                android.widget.TextView(this@TranslateService).apply {
                    this.text = text; textSize = 14f
                    setTextColor(if (on) 0xFFFFFFFF.toInt() else 0xFF1D1B20.toInt())
                    setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = 18 * d
                        setColor(if (on) 0xFF0A5FA8.toInt() else if (enabled) 0xFFF3EDF7.toInt() else 0xFFE0E0E0.toInt())
                    }
                    val lp = android.widget.LinearLayout.LayoutParams(-2, -2).apply { marginEnd = (6 * d).toInt() }
                    layoutParams = lp
                    click?.let { c -> setOnClickListener { c() } }
                }
            val sourceLabel = if (detected != null)
                "🔍 ${com.xtap.app.core.LanguageDetector.displayName(detected)} →"
            else "${settings.sourceLanguage} →"
            row.addView(chip(sourceLabel, on = false, enabled = false))
            for ((lang, label) in quickTargets) {
                row.addView(chip(label, on = settings.targetLanguage == lang) {
                    if (settings.targetLanguage == lang) return@chip
                    lifecycleScope.launch {
                        settingsRepository.setTargetLanguage(lang)
                        dismissResult()
                        showBanner("Dịch sang $label…", 1500)
                        kotlinx.coroutines.delay(450) // let the screen redraw without our overlay
                        bubble?.setBusy(true)
                        orchestrator.run(cropRect = null)
                    }
                })
            }
            row.addView(chip("✕", on = false) { dismissResult() })
            val scroll = android.widget.HorizontalScrollView(this@TranslateService).apply {
                isHorizontalScrollBarEnabled = false
                addView(row)
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 24 * d; setColor(0xF2FFFFFF.toInt()); setStroke(1, 0x33000000)
                }
                elevation = 8 * d
            }
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = android.view.Gravity.BOTTOM
                y = (24 * d).toInt()
                horizontalMargin = 0.03f
            }
            if (runCatching { windowManager?.addView(scroll, lp) }.isSuccess) langBar = scroll
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "XTap · dịch màn hình",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Translate service running"
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val settingsIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val closeIntent = PendingIntent.getService(
            this, 1,
            Intent(this, TranslateService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("XTap · dịch màn hình")
            .setContentText("Translation service running")
            .setSmallIcon(R.drawable.ic_quick_start)
            .setContentIntent(settingsIntent)
            .addAction(R.drawable.ic_settings_noti_svg, "Settings", settingsIntent)
            .addAction(R.drawable.ic_close_noti_svg, "Close", closeIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        bubble?.hide()
        bubble = null
        dismissResult()
        container.screenCaptureManager.release()
        container.translateOrchestrator.cancel()
        isRunning = false
        foregroundStarted = false
        super.onDestroy()
    }

}