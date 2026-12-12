package com.xtap.app.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import androidx.annotation.OptIn
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * OCR engine wrapping ML Kit text recognition.
 *
 * Recognizers are created lazily per script and cached as singletons. Scripts: latin (default), chinese, japanese, korean,
 * devanagari (marathi/hindi/nepali/bengali).
 */
class OcrEngine {

    enum class Script { LATIN, CHINESE, JAPANESE, KOREAN, DEVANAGARI }

    companion object {
        /** Maps a BCP-47 language code to the OCR script to use. */
        fun scriptForLanguage(code: String): Script = when (code.lowercase()) {
            "zh", "zh-cn", "zh-tw", "zh-hk", "zh-hans", "zh-hant" -> Script.CHINESE
            "ja" -> Script.JAPANESE
            "ko" -> Script.KOREAN
            "hi", "mr", "ne", "bn" -> Script.DEVANAGARI
            else -> Script.LATIN
        }
    }

    @Volatile private var latinRecognizer: com.google.mlkit.vision.text.TextRecognizer? = null
    @Volatile private var chineseRecognizer: com.google.mlkit.vision.text.TextRecognizer? = null
    @Volatile private var japaneseRecognizer: com.google.mlkit.vision.text.TextRecognizer? = null
    @Volatile private var koreanRecognizer: com.google.mlkit.vision.text.TextRecognizer? = null
    @Volatile private var devanagariRecognizer: com.google.mlkit.vision.text.TextRecognizer? = null

    private fun recognizer(script: Script): com.google.mlkit.vision.text.TextRecognizer =
        when (script) {
            Script.LATIN -> latinRecognizer
                ?: TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).also { latinRecognizer = it }
            Script.CHINESE -> chineseRecognizer
                ?: TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build()).also { chineseRecognizer = it }
            Script.JAPANESE -> japaneseRecognizer
                ?: TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build()).also { japaneseRecognizer = it }
            Script.KOREAN -> koreanRecognizer
                ?: TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build()).also { koreanRecognizer = it }
            Script.DEVANAGARI -> devanagariRecognizer
                ?: TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build()).also { devanagariRecognizer = it }
        }

    /** Recognizes text in [bitmap]. */
    suspend fun recognize(bitmap: Bitmap, script: Script): List<TextBlock> =
        suspendCancellableCoroutine { cont ->
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer(script).process(image)
                .addOnSuccessListener { text: Text ->
                    cont.resume(extractBlocks(text))
                }
                .addOnFailureListener { e ->
                    if (!cont.isCancelled) cont.resumeWithException(e)
                }
        }

    private fun extractBlocks(text: Text): List<TextBlock> {
        val blocks = mutableListOf<TextBlock>()
        for (block in text.textBlocks) {
            val blockText = block.text.trim()
            if (blockText.isEmpty()) continue
            val bbox = block.boundingBox
            val lines = mutableListOf<String>()
            val lineBoxes = mutableListOf<Rect?>()
            for (line in block.lines) {
                val lineText = line.text.trim()
                if (lineText.isEmpty()) continue
                lines.add(lineText)
                lineBoxes.add(line.boundingBox?.let { Rect(it) })
            }
            if (lines.isEmpty()) continue
            blocks.add(
                TextBlock(
                    text = blockText,
                    lines = lines,
                    boundingBox = bbox?.let { Rect(it) },
                    lineBoundingBoxes = lineBoxes
                )
            )
        }
        return blocks
    }

    fun close() {
        latinRecognizer?.close(); latinRecognizer = null
        chineseRecognizer?.close(); chineseRecognizer = null
        japaneseRecognizer?.close(); japaneseRecognizer = null
        koreanRecognizer?.close(); koreanRecognizer = null
        devanagariRecognizer?.close(); devanagariRecognizer = null
    }
}

/** One OCR block: a paragraph-ish group of lines with its bounding box. */
data class TextBlock(
    val text: String,
    val lines: List<String>,
    val boundingBox: Rect?,
    val lineBoundingBoxes: List<Rect?>
)