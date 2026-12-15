package com.xtap.app.core

import android.content.Context
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Offline English IPA dictionary, built from CMUdict (BSD, Carnegie Mellon
 * University) by tools/build_ipa.py: assets/ipa_en.tgz, one
 * "word<TAB>ipa" per line, lowercase, sorted. The table is loaded once,
 * lazily, off the main thread (see AppContainer).
 */
class IpaDictionary(private val context: Context) {

    @Volatile
    private var table: Map<String, String>? = null

    /**
     * IPA for [text]: one word -> its IPA; 2-4 words -> each word's IPA
     * joined with spaces (null when any word is missing); anything else
     * (empty, unknown word, more than 4 words) -> null.
     */
    suspend fun lookup(text: String): String? {
        val words = text.lowercase()
            .replace(PUNCT, "")
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
        if (words.isEmpty() || words.size > MAX_WORDS) return null
        val map = load()
        val sb = StringBuilder()
        for (w in words) {
            val ipa = map[w] ?: return null
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(ipa)
        }
        return sb.toString()
    }

    private suspend fun load(): Map<String, String> {
        table?.let { return it }
        return withContext(Dispatchers.IO) {
            table ?: synchronized(this) {
                table ?: context.assets.open(ASSET).use { input ->
                    GZIPInputStream(input).bufferedReader().useLines { lines ->
                        val map = HashMap<String, String>(1 shl 18)
                        lines.forEach { line ->
                            val tab = line.indexOf('\t')
                            if (tab > 0) map[line.substring(0, tab)] = line.substring(tab + 1)
                        }
                        map
                    }
                }.also { table = it }
            }
        }
    }

    private companion object {
        // Gzipped TSV. Named .tgz (not .tsv.gz) because AGP decompresses and
        // renames any asset ending in .gz, which would break assets.open().
        const val ASSET = "ipa_en.tgz"
        const val MAX_WORDS = 4

        /** Everything that is not a letter, digit, space, apostrophe or hyphen. */
        val PUNCT = Regex("[^\\p{L}\\p{N}\\s'-]")
    }
}