package com.xtap.app.core

/**
 * Simple LRU cache for translations, keyed by (text, source, target).
 * Thread-safe; used by [TranslateEngine] to avoid re-translating identical blocks.
 */
class TranslationCache(private val maxSize: Int = 256) {

    init {
        require(maxSize > 0) { "maxSize must be positive" }
    }

    private data class Key(val text: String, val from: String, val to: String)

    private val map = object : LinkedHashMap<Key, String>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, String>?): Boolean {
            return size > maxSize
        }
    }

    @Synchronized
    fun get(text: String, from: String, to: String): String? = map[Key(text, from, to)]

    @Synchronized
    fun put(text: String, from: String, to: String, translation: String) {
        map[Key(text, from, to)] = translation
    }

    @Synchronized
    fun size(): Int = map.size

    @Synchronized
    fun clear() = map.clear()
}