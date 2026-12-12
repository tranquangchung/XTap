package com.xtap.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextBlockGrouperTest {

    @Test
    fun `join combines blocks with newline`() {
        val blocks = listOf("Hello", "World", "Foo")
        assertEquals("Hello\nWorld\nFoo", TextBlockGrouper.join(blocks))
    }

    @Test
    fun `join keeps blank blocks as empty lines`() {
        val blocks = listOf("Hello", "", "World")
        assertEquals("Hello\n\nWorld", TextBlockGrouper.join(blocks))
    }

    @Test
    fun `split returns lines when count matches`() {
        val response = "Xin chào\nThế giới\nFoo"
        val result = TextBlockGrouper.split(response, 3)
        assertEquals(listOf("Xin chào", "Thế giới", "Foo"), result)
    }

    @Test
    fun `split returns null when count mismatches`() {
        val response = "Only one line"
        assertNull(TextBlockGrouper.split(response, 3))
    }

    @Test
    fun `split handles crlf`() {
        val response = "Line1\r\nLine2\r\nLine3"
        val result = TextBlockGrouper.split(response, 3)
        assertEquals(listOf("Line1", "Line2", "Line3"), result)
    }

    @Test
    fun `splitWithFallback exact match`() {
        val response = "A\nB\nC"
        val result = TextBlockGrouper.splitWithFallback(response, 3)
        assertEquals(listOf("A", "B", "C"), result)
    }

    @Test
    fun `splitWithFallback too few lines puts all in first`() {
        val response = "SingleLine"
        val result = TextBlockGrouper.splitWithFallback(response, 3)
        assertEquals(3, result.size)
        assertEquals("SingleLine", result[0])
        assertEquals("", result[1])
        assertEquals("", result[2])
    }

    @Test
    fun `splitWithFallback too many lines appends to last`() {
        val response = "A\nB\nC\nD\nE"
        val result = TextBlockGrouper.splitWithFallback(response, 3)
        assertEquals(3, result.size)
        assertEquals("A", result[0])
        assertEquals("B", result[1])
        assertEquals("C\nD\nE", result[2])
    }

    @Test
    fun `nonBlankIndices filters blanks`() {
        val blocks = listOf("a", "", "b", "  ", "c")
        assertEquals(listOf(0, 2, 4), TextBlockGrouper.nonBlankIndices(blocks))
    }

    @Test
    fun `round trip join then split`() {
        val blocks = listOf("Hello", "World")
        val joined = TextBlockGrouper.join(blocks)
        val split = TextBlockGrouper.split(joined, blocks.size)
        assertEquals(blocks, split)
    }
}