package com.xtap.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationCacheTest {

    @Test
    fun `put and get returns cached value`() {
        val cache = TranslationCache(3)
        cache.put("hello", "en", "vi", "xin chào")
        assertEquals("xin chào", cache.get("hello", "en", "vi"))
    }

    @Test
    fun `get returns null for missing key`() {
        val cache = TranslationCache(3)
        assertNull(cache.get("hello", "en", "vi"))
    }

    @Test
    fun `different language pair is a different key`() {
        val cache = TranslationCache(3)
        cache.put("hello", "en", "vi", "xin chào")
        assertNull(cache.get("hello", "en", "fr"))
        assertNull(cache.get("hello", "fr", "vi"))
    }

    @Test
    fun `evicts least recently used when full`() {
        val cache = TranslationCache(2)
        cache.put("a", "en", "vi", "A")
        cache.put("b", "en", "vi", "B")
        // Access "a" so "b" becomes LRU
        cache.get("a", "en", "vi")
        cache.put("c", "en", "vi", "C")
        // "b" should have been evicted
        assertNull(cache.get("b", "en", "vi"))
        assertEquals("A", cache.get("a", "en", "vi"))
        assertEquals("C", cache.get("c", "en", "vi"))
        assertEquals(2, cache.size())
    }

    @Test
    fun `clear removes all entries`() {
        val cache = TranslationCache(3)
        cache.put("a", "en", "vi", "A")
        cache.put("b", "en", "vi", "B")
        cache.clear()
        assertEquals(0, cache.size())
        assertNull(cache.get("a", "en", "vi"))
    }

    @Test
    fun `overwrites existing key`() {
        val cache = TranslationCache(3)
        cache.put("a", "en", "vi", "A1")
        cache.put("a", "en", "vi", "A2")
        assertEquals("A2", cache.get("a", "en", "vi"))
        assertEquals(1, cache.size())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `zero max size throws`() {
        TranslationCache(0)
    }
}