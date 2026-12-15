package com.xtap.app

import android.app.Application
import android.os.StrictMode
import com.xtap.app.core.IpaDictionary
import com.xtap.app.core.LanguageDetector
import com.xtap.app.core.OcrEngine
import com.xtap.app.core.ScreenCaptureManager
import com.xtap.app.core.TranslateEngine
import com.xtap.app.core.TranslateOrchestrator
import com.xtap.app.data.HistoryRepository
import com.xtap.app.data.SettingsRepository
import com.xtap.app.data.historyDataStore
import com.xtap.app.data.settingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Application class. Keeps onCreate light (cold-start requirement):
 * - only builds the manual DI container (all engines lazy);
 * - warms DataStore settings on a BACKGROUND dispatcher (never blocks the
 *   first frame);
 * - ML Kit recognizers and the OkHttp client are created on first use, off
 *   the main thread.
 */
class XTapApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        com.xtap.app.core.DiagLog.init(this)
        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads().detectDiskWrites().detectNetwork()
                    .penaltyLog()
                    .build()
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder()
                    .detectLeakedSqlLiteObjects().detectActivityLeaks()
                    .penaltyLog()
                    .build()
            )
        }
        container = AppContainer(this)
        // Warm the settings DataStore off the main thread so the first UI
        // composition doesn't pay the disk-read cost.
        container.warmUp()
    }
}

/**
 * Manual DI container (no Hilt/Koin). Engines are created lazily so app start
 * stays fast.
 */
class AppContainer(private val app: Application) {

    /** Background dispatcher for all lazy init work. */
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(app.settingsDataStore)
    }

    val historyRepository: HistoryRepository by lazy {
        HistoryRepository(app.historyDataStore)
    }

    val screenCaptureManager: ScreenCaptureManager by lazy {
        ScreenCaptureManager(app)
    }

    val ocrEngine: OcrEngine by lazy { OcrEngine() }

    val translateEngine: TranslateEngine by lazy {
        TranslateEngine(app.packageName)
    }

    val languageDetector: LanguageDetector by lazy { LanguageDetector() }

    /** Offline English IPA dictionary (CMUdict), loaded lazily on first use. */
    val ipaDictionary: IpaDictionary by lazy { IpaDictionary(app) }

    val translateOrchestrator: TranslateOrchestrator by lazy {
        TranslateOrchestrator(
            context = app,
            settingsRepository = settingsRepository,
            captureManager = screenCaptureManager,
            ocrEngine = ocrEngine,
            translateEngine = translateEngine,
            languageDetector = languageDetector
        )
    }

    /** Fire-and-forget warm-up; never touches the main thread. */
    fun warmUp() {
        backgroundScope.launch {
            runCatching { settingsRepository.settingsFlow.first() }
        }
    }
}