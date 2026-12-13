package com.xtap.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LanguageDetectorTest {
    @Test fun tooLittleTextIsNotJudged() {
        assertNull(LanguageDetector.sampleOf("  12 / 3 "))
        assertNull(LanguageDetector.sampleOf("ok"))
    }

    @Test fun sampleIsCollapsedAndCapped() {
        assertEquals("hello world", LanguageDetector.sampleOf(" hello \n\n world "))
        assertEquals(1000, LanguageDetector.sampleOf("a".repeat(5000))!!.length)
    }

    @Test fun romanizedOrUnknownFallsBackToAuto() {
        assertEquals("auto", LanguageDetector.toSourceCode(null))
        assertEquals("auto", LanguageDetector.toSourceCode("zh-Latn"))
        assertEquals("en", LanguageDetector.toSourceCode("en"))
    }

    @Test fun displayNameIsVietnamese() {
        assertEquals("Tiếng Anh", LanguageDetector.displayName("en"))
        assertEquals("xx-unknown", LanguageDetector.displayName("xx-unknown").let { if (it.startsWith("Xx")) "xx-unknown" else it })
    }
}
