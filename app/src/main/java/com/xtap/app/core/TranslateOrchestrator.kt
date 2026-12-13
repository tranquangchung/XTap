package com.xtap.app.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import com.xtap.app.data.Languages
import com.xtap.app.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Result of one translate pipeline run. */
sealed class PipelineResult {
    data class Loading(val blockCount: Int) : PipelineResult()
    data class Success(
        val blocks: List<TranslatedBlock>,
        val engine: String,
        val realProvider: String,
        /** Language found by Language ID when the source is "Auto" (BCP-47), else null. */
        val detectedLanguage: String? = null
    ) : PipelineResult()

    data class Error(val message: String) : PipelineResult()
}

data class TranslatedBlock(
    val original: String,
    val translated: String,
    val boundingBox: Rect?,
    val lineBoundingBoxes: List<Rect?>
)

/**
 * Orchestrates: capture -> OCR -> translate -> result.
 * Runs entirely off the main thread; exposes a StateFlow for the overlay UI.
 */
class TranslateOrchestrator(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val captureManager: ScreenCaptureManager,
    private val ocrEngine: OcrEngine,
    private val translateEngine: TranslateEngine,
    private val languageDetector: LanguageDetector
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var currentJob: kotlinx.coroutines.Job? = null
    private val cache = TranslationCache(256)
    private val mutex = Mutex()

    private val _result = MutableStateFlow<PipelineResult>(PipelineResult.Error(""))
    val result: StateFlow<PipelineResult> = _result.asStateFlow()

    /**
     * Runs the full pipeline for the current screen.
     * [cropRect] optional region (crop mode); null = full screen.
     */
    fun run(cropRect: Rect? = null) {
        currentJob?.cancel()
        currentJob = scope.launch {
            _result.value = PipelineResult.Loading(0)
            val self = coroutineContext[kotlinx.coroutines.Job]
            val watchdog = scope.launch {
                kotlinx.coroutines.delay(30_000)
                DiagLog.log("pipeline timeout (30s)")
                self?.cancel()
                _result.value = PipelineResult.Error("Dịch quá lâu (30 giây). Kiểm tra mạng rồi thử lại.")
            }
            try {
                val settings = settingsRepository.settingsFlow.first()

                // 1. Capture + downscale
                DiagLog.log("tap: capture start (ready=${captureManager.isReady})")
                val bitmap = captureManager.capture(cropRect)
                DiagLog.log("capture: ${bitmap?.let { "${it.width}x${it.height}" } ?: "NULL"}")
                if (bitmap == null) {
                    _result.value = PipelineResult.Error("Không chụp được màn hình. Thử bấm lại bong bóng.")
                    return@launch
                }

                // 2. OCR (off main thread)
                var sourceCode = if (settings.sourceLanguage == Languages.AUTO) {
                    "auto"
                } else {
                    Languages.toBcp47(settings.sourceLanguage)
                }
                val script = if (sourceCode == "auto") OcrEngine.Script.LATIN
                else OcrEngine.scriptForLanguage(sourceCode)

                val blocks = try {
                    // OCR runs on the downscaled bitmap: map boxes back to the
                    // real screen, otherwise the overlay lands in the wrong place.
                    ocrEngine.recognize(bitmap, script).map { b ->
                        b.copy(
                            boundingBox = captureManager.toScreen(b.boundingBox),
                            lineBoundingBoxes = b.lineBoundingBoxes.map { captureManager.toScreen(it) }
                        )
                    }
                } finally {
                    // Release the full-size bitmap right after OCR (low idle
                    // RAM requirement); blocks only keep small Rects/Strings.
                    bitmap.recycle()
                }

                DiagLog.log("ocr: ${blocks.size} blocks (script=$script)")
                if (blocks.isEmpty()) {
                    _result.value = PipelineResult.Error("Không thấy chữ nào trên màn hình")
                    return@launch
                }

                _result.value = PipelineResult.Loading(blocks.size)

                // 2b. Auto source: identify the language on-device first, so
                // the translator gets a real source code (better results and
                // a more precise cache key) and the overlay can show it.
                // "Smart language detect" also overrides a fixed source when
                // the text is clearly in another language (e.g. source set to
                // English but the screen is French).
                var detected: String? = null
                if (sourceCode == "auto" || settings.smartLanguage) {
                    val found = languageDetector.detect(blocks.joinToString("\n") { it.text })
                    val code = LanguageDetector.toSourceCode(found)
                    if (code != "auto") {
                        if (code != sourceCode) detected = found
                        sourceCode = code
                    } else if (sourceCode == "auto") detected = null
                    DiagLog.log("langid: ${found ?: "und"} -> source=$sourceCode")
                }

                // 3. Translate with cache + batching
                val targetCode = Languages.toBcp47(settings.targetLanguage)
                val engine = settings.translationEngine

                val translatedBlocks = mutex.withLock {
                    val results = mutableListOf<String>()
                    val pendingIndices = mutableListOf<Int>()

                    // Cache lookup first
                    for ((index, block) in blocks.withIndex()) {
                        val cached = cache.get(block.text, sourceCode, targetCode)
                        if (cached != null) {
                            results.add(cached)
                        } else {
                            results.add("")
                            pendingIndices.add(index)
                        }
                    }

                    // Translate pending blocks in one batched call
                    if (pendingIndices.isNotEmpty()) {
                        val pendingTexts = pendingIndices.map { blocks[it].text }
                        val translateResult = translateEngine.translateBlocks(
                            pendingTexts, sourceCode, targetCode, engine
                        )
                        when (translateResult) {
                            is TranslateResult.Success -> {
                                val split = TextBlockGrouper.splitWithFallback(
                                    translateResult.translated, pendingTexts.size
                                )
                                for ((i, index) in pendingIndices.withIndex()) {
                                    val translated = split.getOrElse(i) { "" }
                                    results[index] = translated
                                    cache.put(blocks[index].text, sourceCode, targetCode, translated)
                                }
                            }
                            is TranslateResult.Failure -> {
                                // Abort the whole run: do NOT emit a Success
                                // with empty blocks (the service would save an
                                // empty history entry and mask the error).
                                throw translateException(translateResult.message)
                            }
                        }
                    }

                    blocks.mapIndexed { index, block ->
                        TranslatedBlock(
                            original = block.text,
                            translated = results[index],
                            boundingBox = block.boundingBox,
                            lineBoundingBoxes = block.lineBoundingBoxes
                        )
                    }
                }

                _result.value = PipelineResult.Success(
                    blocks = translatedBlocks,
                    engine = engine,
                    realProvider = "",
                    detectedLanguage = detected
                )
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                DiagLog.log("pipeline error: ${e.javaClass.simpleName}: ${e.message}")
                _result.value = PipelineResult.Error("Dịch lỗi: " + (e.message ?: "không rõ nguyên nhân"))
            } finally {
                watchdog.cancel()
            }
        }
    }

    fun cancel() {
        currentJob?.cancel()
        currentJob = null
    }
}

/** Internal marker exception so a translate failure surfaces as PipelineResult.Error. */
private class TranslateRunException(message: String) : Exception(message)

private fun translateException(message: String): TranslateRunException =
    TranslateRunException(message)