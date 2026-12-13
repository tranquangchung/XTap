package com.xtap.app.core

import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume

/**
 * On-device language identification (ML Kit Language ID, bundled model,
 * no network). Used when the source language is "Auto": the OCR text is
 * identified first, so the translator gets a real source code instead of
 * "auto" and the overlay can show what was detected.
 */
class LanguageDetector {

    private val client by lazy {
        LanguageIdentification.getClient(
            LanguageIdentificationOptions.Builder()
                .setConfidenceThreshold(MIN_CONFIDENCE)
                .build()
        )
    }

    /** BCP-47 code of [text] (e.g. "en", "vi", "zh-Latn"), or null when unsure. */
    suspend fun detect(text: String): String? {
        val sample = sampleOf(text) ?: return null
        return suspendCancellableCoroutine { cont ->
            client.identifyLanguage(sample)
                .addOnSuccessListener { code -> cont.resume(code.takeUnless { it == UNDETERMINED }) }
                .addOnFailureListener { cont.resume(null) }
        }
    }

    fun close() = client.close()

    companion object {
        const val UNDETERMINED = "und"
        const val MIN_CONFIDENCE = 0.5f
        private const val MAX_SAMPLE = 1000

        /** Trimmed, length-capped sample; null when there is too little text to judge. */
        fun sampleOf(text: String): String? {
            val t = text.replace(Regex("\\s+"), " ").trim()
            if (t.count { it.isLetter() } < 3) return null
            return t.take(MAX_SAMPLE)
        }

        /**
         * Code usable by the translator: ML Kit returns romanized variants
         * like "zh-Latn" / "ja-Latn" (pinyin, romaji) that translators don't
         * accept as a source, so those fall back to "auto".
         */
        fun toSourceCode(code: String?): String =
            if (code == null || code.contains("-Latn")) "auto" else code

        /** Vietnamese display name ("Tiếng Anh"); the raw code if unknown. */
        fun displayName(code: String): String {
            val name = Locale.forLanguageTag(code).getDisplayLanguage(Locale("vi"))
            return if (name.isBlank() || name == code) code
            else name.replaceFirstChar { it.titlecase(Locale("vi")) }
        }
    }
}
