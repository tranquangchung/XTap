package com.xtap.app.ui

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.xtap.app.R
import com.xtap.app.XTapApp
import com.xtap.app.core.LanguageDetector
import com.xtap.app.core.TranslateResult
import com.xtap.app.data.Languages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * "Quick search": a small full-width lookup box that floats over every app.
 * Type (or paste) a word while reading in another app and get the meaning
 * without switching apps. Works without screen capture.
 *
 * The box UI itself lives in [QuickDictBox] (plain Views, no WindowManager);
 * this service owns the window, keyboard focus, clipboard and the lookup.
 *
 * Focus: the box only takes keyboard focus while you are typing in it.
 * Touching anywhere outside gives focus back to the app underneath.
 *
 * Panel ⇄ bubble: ✕ on the panel minimizes it to a [FloatingBubbleView]
 * (the service keeps running, the box instance - and its text and last
 * result - is reused). Tapping the bubble brings the panel back at the same
 * position; holding it ~2 s (swell/shake/pop) stops Quick search.
 */
class QuickDictService : Service() {

    companion object {
        private const val CHANNEL_ID = "xtap_quick_dict"
        private const val NOTIF_ID = 2002
        const val ACTION_STOP = "com.xtap.app.QUICK_DICT_STOP"
        private const val NO_ENGLISH_VOICE =
            "Máy chưa có giọng đọc tiếng Anh (Cài đặt › Chuyển văn bản thành giọng nói)"

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running

        private const val EXTRA_AS_BUBBLE = "as_bubble"

        /** [asBubble]: start as the bubble (like Start translate); tap it for the panel. */
        fun start(context: Context, asBubble: Boolean = false) {
            context.startForegroundService(
                Intent(context, QuickDictService::class.java).putExtra(EXTRA_AS_BUBBLE, asBubble)
            )
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, QuickDictService::class.java).apply { action = ACTION_STOP }
            )
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var lookupJob: Job? = null
    private lateinit var wm: WindowManager
    private var root: LinearLayout? = null
    private var lp: WindowManager.LayoutParams? = null
    private var box: QuickDictBox? = null
    private var bubble: FloatingBubbleView? = null
    private var minimized = false

    /** User-chosen window position (BOTTOM gravity: y counts up from the bottom). */
    private var baseY = 0
    /** Current IME height; the window sits at baseY + imeHeight. */
    private var imeHeight = 0
    /** English side of the last result, spoken by the 🔊 button. */
    private var speakText: String? = null
    private var tts: TextToSpeech? = null
    /** 0 = not created, 1 = initializing, 2 = ready, 3 = no English voice. */
    private var ttsState = 0

    private val dark: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "XTap · Quick search", NotificationManager.IMPORTANCE_MIN)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Always enter foreground first (startForegroundService contract).
        ServiceCompat.startForeground(
            this, NOTIF_ID, buildNotification(),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
        if (intent?.action == ACTION_STOP) {
            closeWithPop()
            return START_NOT_STICKY
        }
        if (!android.provider.Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        // Notification tap: show the panel (bubble → panel when minimized).
        val asBubble = intent?.getBooleanExtra(EXTRA_AS_BUBBLE, false) == true
        when {
            root == null && asBubble -> {
                showWindow(attach = false)
                minimized = true
                showBubble()
            }
            minimized && !asBubble -> restorePanel()
            root == null -> showWindow()
        }
        _running.value = true
        return START_NOT_STICKY
    }

    private var closing = false

    /** Turned off from the Home button / notification: the bubble bursts like
     *  hold-to-close, or the open panel puffs out, then the service stops. */
    private fun closeWithPop() {
        if (closing) return
        closing = true
        android.os.Handler(mainLooper).postDelayed({ stopSelf() }, 1500)
        val b = bubble
        val r = root
        when {
            b != null && b.isShowing -> b.popAndHide { stopSelf() }
            r != null && !minimized && r.isAttachedToWindow -> {
                dropFocus()
                r.animate().scaleX(1.08f).scaleY(1.08f).alpha(0f).setDuration(260)
                    .withEndAction { stopSelf() }.start()
            }
            else -> stopSelf()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        tts?.shutdown()
        tts = null
        bubble?.hide()
        bubble = null
        root?.let { runCatching { wm.removeViewImmediate(it) } }
        root = null
        box = null
        _running.value = false
        super.onDestroy()
    }

    // ---------------------------------------------------------------- window

    private fun showWindow(attach: Boolean = true) {
        val b = QuickDictBox(
            this, dark,
            onClose = { minimizePanel() },
            onLookup = { lookup() },
            onPaste = { pasteClipboard() },
            onInputFocus = { takeFocus() },
            onSpeak = { speak() }
        )
        box = b
        makeDraggable(b.header)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            // Bottom panel: y counts up from the bottom (above the nav bar).
            gravity = Gravity.BOTTOM or Gravity.START
            x = 0
            y = b.dp(16)
            // System fallback; the insets listener below does the real lifting.
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }
        baseY = params.y
        // Small side margin so the rounded corners show.
        val frame = LinearLayout(this).apply {
            setPadding(b.dp(6), 0, b.dp(6), 0)
            addView(b.view, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            setOnTouchListener { _, e ->
                // Touch outside the box: hand keyboard focus back to the app below.
                if (e.action == MotionEvent.ACTION_OUTSIDE) dropFocus()
                false
            }
        }
        root = frame
        lp = params
        // Keep the box above the keyboard: lift the window by the IME height.
        ViewCompat.setOnApplyWindowInsetsListener(frame) { v, insets ->
            imeHeight = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            lp?.let { p ->
                p.y = baseY + imeHeight
                runCatching { wm.updateViewLayout(v, p) }
            }
            insets
        }
        if (attach) {
            wm.addView(frame, params)
            ViewCompat.requestApplyInsets(frame)
        }
    }

    private fun makeDraggable(handle: View) {
        var startY = 0
        var touchY = 0f
        handle.setOnTouchListener { _, e ->
            val params = lp ?: return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { startY = baseY; touchY = e.rawY; true }
                MotionEvent.ACTION_MOVE -> {
                    val b = box ?: return@setOnTouchListener true
                    // BOTTOM gravity: dragging up must increase y (invert delta).
                    val maxY = resources.displayMetrics.heightPixels - b.dp(120)
                    baseY = (startY - (e.rawY - touchY).toInt()).coerceIn(0, maxY)
                    params.y = baseY + imeHeight
                    root?.let { runCatching { wm.updateViewLayout(it, params) } }
                    true
                }
                else -> true
            }
        }
    }

    // ----------------------------------------------------------------- focus

    private fun setFocusable(on: Boolean) {
        val params = lp ?: return
        val flag = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        val was = params.flags and flag == 0
        if (was == on) return
        params.flags = if (on) params.flags and flag.inv() else params.flags or flag
        root?.let { runCatching { wm.updateViewLayout(it, params) } }
    }

    private fun takeFocus() {
        setFocusable(true)
        val input = box?.input ?: return
        input.requestFocus()
        input.post {
            getSystemService(InputMethodManager::class.java)
                .showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun dropFocus() {
        val input = box?.input ?: return
        getSystemService(InputMethodManager::class.java)
            .hideSoftInputFromWindow(input.windowToken, 0)
        input.clearFocus()
        setFocusable(false)
    }

    // ------------------------------------------------------------ panel ⇄ bubble

    /** ✕ on the panel: hide it, show the bubble. Service and box stay alive,
     *  so the typed text and the last result are kept. */
    private fun minimizePanel() {
        dropFocus()
        root?.let { runCatching { wm.removeViewImmediate(it) } }
        minimized = true
        showBubble()
    }

    /** Bubble tap: hide the bubble, bring the panel back at the same spot. */
    private fun restorePanel() {
        bubble?.hide()
        bubble = null
        val r = root ?: return
        val p = lp ?: return
        minimized = false
        runCatching { wm.addView(r, p) }
        ViewCompat.requestApplyInsets(r)
    }

    private fun showBubble() {
        if (bubble != null) return
        scope.launch {
            val settings = (application as XTapApp).container
                .settingsRepository.settingsFlow.first()
            bubble = FloatingBubbleView(
                context = this@QuickDictService,
                onTap = { restorePanel() },
                onLongPress = {
                    android.widget.Toast.makeText(
                        this@QuickDictService, "Đã tắt Quick search",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    stopSelf()
                },
                iconSizeDp = settings.iconSize,
                autoMoveDim = settings.autoMoveDim,
                edgeHidePercent = settings.iconEdgeHide,
                iconRes = R.drawable.ic_qs_bubble,
                startYFraction = 0.55f
            ).also { runCatching { it.show() } }
        }
    }

    private fun pasteClipboard() {
        // Android 10+ only lets the focused window read the clipboard, so take
        // focus first and read it on the next frame.
        takeFocus()
        val b = box ?: return
        b.input.post {
            val text = runCatching {
                getSystemService(ClipboardManager::class.java).primaryClip
                    ?.getItemAt(0)?.coerceToText(this)?.toString()
            }.getOrNull()?.trim().orEmpty()
            if (text.isEmpty()) {
                b.showMessage("Bộ nhớ tạm trống. Hãy sao chép từ cần tra trước.")
            } else {
                b.input.setText(text.take(500))
                b.input.setSelection(b.input.text.length)
                lookup()
            }
        }
    }

    private fun showMessage(msg: String) {
        box?.showMessage(msg)
    }

    // ---------------------------------------------------------- pronunciation

    /** 🔊 (or tapping the bold word): speak the English side, offline. */
    private fun speak() {
        val text = speakText?.trim().orEmpty()
        if (text.isEmpty()) return
        when (ttsState) {
            2 -> tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "xtap-quick")
            3 -> showMessage(NO_ENGLISH_VOICE)
            0 -> {
                ttsState = 1
                tts = TextToSpeech(this) { status ->
                    val engine = tts ?: return@TextToSpeech
                    if (status != TextToSpeech.SUCCESS) {
                        ttsState = 3
                        showMessage(NO_ENGLISH_VOICE)
                        return@TextToSpeech
                    }
                    val lang = engine.setLanguage(Locale.US)
                    if (lang == TextToSpeech.LANG_MISSING_DATA ||
                        lang == TextToSpeech.LANG_NOT_SUPPORTED
                    ) {
                        ttsState = 3
                        showMessage(NO_ENGLISH_VOICE)
                    } else {
                        engine.setSpeechRate(0.9f)
                        ttsState = 2
                        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "xtap-quick")
                    }
                }
            }
            else -> {} // initializing: the first tap speaks once ready
        }
    }

    // ------------------------------------------------------------ lookup

    private fun lookup() {
        val b = box ?: return
        val query = b.input.text.toString().trim()
        if (query.isEmpty()) { showMessage("Hãy nhập từ cần tra."); return }
        dropFocus()
        showMessage("Đang tra “$query”…")
        lookupJob?.cancel()
        lookupJob = scope.launch {
            val container = (application as XTapApp).container
            val settings = container.settingsRepository.settingsFlow.first()
            val target = Languages.toBcp47(settings.targetLanguage)
            var from = if (settings.sourceLanguage == Languages.AUTO) "auto"
                else Languages.toBcp47(settings.sourceLanguage)
            var to = target
            val found = runCatching { container.languageDetector.detect(query) }.getOrNull()
            val code = LanguageDetector.toSourceCode(found)
            if (code != "auto") from = code
            // Typed in the target language already (e.g. Vietnamese): look it up
            // the other way round, into the reading language (English by default).
            val reverse = code.substringBefore('-') == target.substringBefore('-')
            if (reverse) {
                to = if (settings.sourceLanguage == Languages.AUTO) "en"
                    else Languages.toBcp47(settings.sourceLanguage)
                if (to.substringBefore('-') == target.substringBefore('-')) to = "en"
            }
            val res = container.translateEngine.translateBlocks(
                listOf(query), from, to, settings.translationEngine
            )
            when (res) {
                is TranslateResult.Success -> {
                    val fromName = if (from == "auto") "" else LanguageDetector.displayName(from) + " → "
                    // IPA only for English queries; reverse lookups show the IPA
                    // of the English result instead.
                    val ipa = if (reverse) container.ipaDictionary.lookup(res.translated)
                    else if (code == "en" || from == "en" || from == "auto") {
                        container.ipaDictionary.lookup(query)
                    } else null
                    speakText = if (reverse) res.translated else query
                    b.showResult(
                        query, res.translated, fromName + LanguageDetector.displayName(to), ipa
                    )
                }
                is TranslateResult.Failure -> showMessage("Không tra được: ${res.message}")
            }
        }
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getService(
            this, 1, Intent(this, QuickDictService::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 2, Intent(this, QuickDictService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_quick_start)
            .setContentTitle("Quick search đang bật")
            .setContentText("Ô tra từ nổi trên mọi ứng dụng")
            .setContentIntent(open)
            .addAction(0, "Tắt", stop)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }
}