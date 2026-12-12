package com.xtap.app.core

/**
 * Groups OCR text blocks for a single translate call and splits the response
 * back into per-block results.
 *
 * The backend expects all blocks joined by "\n" in ONE request and required the
 * response to contain exactly the same number of lines (otherwise it showed
 * "Failed translate"). We replicate that contract, with a safety fallback:
 * if the line count does not match, we fall back to per-block results where
 * possible instead of failing the whole translation.
 */
object TextBlockGrouper {

    /** Joins blocks into one payload. Empty/blank blocks are kept as empty lines. */
    fun join(blocks: List<String>): String = blocks.joinToString("\n")

    /**
     * Splits a translation response back into blocks.
     * Returns null when the line count does not match the input (caller decides
     * whether to retry or fall back).
     */
    fun split(response: String, blockCount: Int): List<String>? {
        // Normalize \r\n -> \n.
        val normalized = response.replace("\r\n", "\n")
        val lines = normalized.split("\n")
        return if (lines.size == blockCount) lines else null
    }

    /**
     * Splits with fallback: if counts match, use lines; otherwise return the
     * whole response for the first block and empty strings for the rest
     * (better than losing everything).
     */
    fun splitWithFallback(response: String, blockCount: Int): List<String> {
        val exact = split(response, blockCount)
        if (exact != null) return exact
        val normalized = response.replace("\r\n", "\n")
        val lines = normalized.split("\n")
        return when {
            lines.isEmpty() -> List(blockCount) { "" }
            lines.size > blockCount -> lines.take(blockCount).toMutableList().apply {
                // append leftovers to the last block
                this[blockCount - 1] = lines.drop(blockCount - 1).joinToString("\n")
            }
            else -> {
                val out = MutableList(blockCount) { "" }
                out[0] = lines[0]
                out
            }
        }
    }

    /** Indexes of non-blank blocks (used to skip empty OCR blocks). */
    fun nonBlankIndices(blocks: List<String>): List<Int> =
        blocks.indices.filter { blocks[it].isNotBlank() }
}