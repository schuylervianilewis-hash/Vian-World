package com.example.feature.reader

/**
 * A bounded TextToSpeech utterance mapped back to its exact character range in the source chapter.
 * TextToSpeech engines can reject very large utterances, so long paragraphs are split without
 * losing the source offsets required for Reader highlighting and resume.
 */
internal data class ReaderTtsChunk(
    val text: String,
    val startOffset: Int
) {
    val endOffset: Int
        get() = startOffset + text.length
}

internal data class ReaderTtsPosition(
    val chunkIndex: Int,
    val offsetWithinChunk: Int
)

/** Pure text/offset logic shared by the playback service and unit tests. */
internal object ReaderTtsTextNavigator {
    const val DEFAULT_MAX_UTTERANCE_CHARS = 3000

    fun createChunks(
        source: String,
        maxUtteranceChars: Int = DEFAULT_MAX_UTTERANCE_CHARS
    ): List<ReaderTtsChunk> {
        if (source.isBlank()) return emptyList()
        val limit = maxUtteranceChars.coerceAtLeast(128)
        val chunks = ArrayList<ReaderTtsChunk>()

        Regex("[^\\n]+").findAll(source).forEach { line ->
            val lineStart = line.range.first
            val lineEnd = line.range.last + 1
            var cursor = lineStart
            while (cursor < lineEnd && source[cursor].isWhitespace()) cursor++
            var contentEnd = lineEnd
            while (contentEnd > cursor && source[contentEnd - 1].isWhitespace()) contentEnd--
            if (cursor >= contentEnd) return@forEach

            while (cursor < contentEnd) {
                var end = minOf(cursor + limit, contentEnd)
                if (end < contentEnd) {
                    val boundary = source.lastIndexOfAny(charArrayOf(' ', '\\t'), end - 1)
                    if (boundary > cursor + limit / 2) end = boundary
                }
                while (end > cursor && source[end - 1].isWhitespace()) end--
                if (end <= cursor) end = minOf(cursor + limit, contentEnd)

                val chunkText = source.substring(cursor, end)
                if (chunkText.isNotBlank()) {
                    chunks += ReaderTtsChunk(chunkText, cursor)
                }
                cursor = end
                while (cursor < contentEnd && source[cursor].isWhitespace()) cursor++
            }
        }
        return chunks
    }

    /**
     * Finds the first utterance containing [characterOffset]. An offset in the whitespace between
     * chunks advances to the next spoken character; an offset beyond the chapter returns the
     * terminal position so the caller can advance to the next chapter rather than repeat text.
     */
    fun resolvePosition(
        chunks: List<ReaderTtsChunk>,
        characterOffset: Int
    ): ReaderTtsPosition {
        if (chunks.isEmpty()) return ReaderTtsPosition(0, 0)
        val offset = characterOffset.coerceAtLeast(0)
        val index = chunks.indexOfFirst { offset < it.endOffset }
        if (index < 0) return ReaderTtsPosition(chunks.size, 0)
        val chunk = chunks[index]
        return ReaderTtsPosition(
            chunkIndex = index,
            offsetWithinChunk = (offset - chunk.startOffset).coerceIn(0, chunk.text.length)
        )
    }
}
