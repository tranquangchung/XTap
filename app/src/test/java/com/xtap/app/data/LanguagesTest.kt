package com.xtap.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LanguagesTest {

    @Test
    fun `toBcp47 maps known languages`() {
        assertEquals("en", Languages.toBcp47("English"))
        assertEquals("vi", Languages.toBcp47("Vietnamese"))
        assertEquals("zh", Languages.toBcp47("Chinese - Simplified"))
        assertEquals("zh-TW", Languages.toBcp47("Chinese - Traditional"))
        assertEquals("pt-BR", Languages.toBcp47("Portuguese (Brazil)"))
        assertEquals("ja", Languages.toBcp47("Japanese"))
        assertEquals("ko", Languages.toBcp47("Korean"))
        assertEquals("auto", Languages.toBcp47("Auto (Latin Characters)"))
        assertEquals("th", Languages.toBcp47("Thai"))
        assertEquals("ru", Languages.toBcp47("Russian"))
    }

    @Test
    fun `toBcp47 token fallback`() {
        // "Scots Gaelic" -> token "scots" -> gd (override)
        assertEquals("gd", Languages.toBcp47("Scots Gaelic"))
        // Unknown language returns input unchanged
        assertEquals("Klingon", Languages.toBcp47("Klingon"))
    }

    @Test
    fun `fixLegacyCode normalizes old codes`() {
        assertEquals("id", Languages.fixLegacyCode("in"))
        assertEquals("he", Languages.fixLegacyCode("iw"))
        assertEquals("jv", Languages.fixLegacyCode("jw"))
        assertEquals("no", Languages.fixLegacyCode("nb"))
        assertEquals("no", Languages.fixLegacyCode("nn"))
        assertEquals("fil", Languages.fixLegacyCode("tl"))
        assertEquals("en", Languages.fixLegacyCode("en"))
    }

    @Test
    fun `source list contains auto`() {
        org.junit.Assert.assertTrue(Languages.SOURCE_LIST.contains("Auto (Latin Characters)"))
    }

    @Test
    fun `target list does not contain auto`() {
        org.junit.Assert.assertTrue(!Languages.TARGET_LIST.contains("Auto (Latin Characters)"))
    }

    @Test
    fun `source list size matches expected`() {
        assertEquals(95, Languages.SOURCE_LIST.size)
    }

    @Test
    fun `target list size matches expected`() {
        assertEquals(107, Languages.TARGET_LIST.size)
    }

    @Test
    fun `multi language list size`() {
        assertEquals(13, Languages.MULTI_LANGUAGE.size)
    }
}