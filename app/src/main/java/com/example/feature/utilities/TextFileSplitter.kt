package com.example.feature.utilities

import java.io.BufferedReader
import java.io.Reader
import java.io.Writer

/**
 * Streaming line-based split helpers. The source is read twice (count, then export) so large
 * logs are never loaded into memory as one String.
 */
object TextFileSplitter {
    fun countLines(reader: Reader): Int {
        var count = 0
        BufferedReader(reader).use { input ->
            while (input.readLine() != null) count++
        }
        return count
    }

    fun parseSplitAfterLines(raw: String, totalLines: Int): List<Int> {
        require(totalLines >= 2) { "The selected file must contain at least two lines." }
        val tokens = raw.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        require(tokens.isNotEmpty()) { "Enter at least one line number." }
        val values = tokens.map { token ->
            token.toIntOrNull() ?: throw IllegalArgumentException("Invalid line number: $token")
        }
        require(values.distinct().size == values.size) { "A split line was entered more than once." }
        val sorted = values.sorted()
        require(sorted.all { it in 1 until totalLines }) {
            "Split points must be between line 1 and line ${totalLines - 1}."
        }
        return sorted
    }

    fun buildPartNames(sourceName: String, partCount: Int, exportMarkdown: Boolean): List<String> {
        require(partCount >= 2) { "At least two output parts are required." }
        val dot = sourceName.lastIndexOf('.').takeIf { it > 0 }
        val base = if (dot != null) sourceName.substring(0, dot) else sourceName.ifBlank { "Text file" }
        val originalExtension = if (dot != null) sourceName.substring(dot) else ".txt"
        val extension = if (exportMarkdown) ".md" else originalExtension
        return (1..partCount).map { part -> "$base part $part$extension" }
    }

    /**
     * Writes one output per part. A split point is the last line included in the preceding part.
     * Output writers are closed even if the source or a later writer fails.
     */
    fun split(
        reader: Reader,
        splitAfterLines: List<Int>,
        createWriter: (partNumber: Int) -> Writer
    ): Int {
        val boundaries = splitAfterLines.distinct().sorted()
        require(boundaries.isNotEmpty()) { "At least one split point is required." }
        require(boundaries.first() > 0) { "Split points must be positive line numbers." }

        var partNumber = 1
        var activeWriter: Writer? = null
        try {
            val firstWriter = createWriter(partNumber)
            activeWriter = firstWriter
            BufferedReader(reader).use { input ->
                var currentWriter: Writer = firstWriter
                var lineNumber = 0
                var line = input.readLine()
                while (line != null) {
                    lineNumber++
                    currentWriter.write(line)
                    currentWriter.write('\\n')
                    if (lineNumber in boundaries) {
                        currentWriter.close()
                        partNumber++
                        currentWriter = createWriter(partNumber)
                        activeWriter = currentWriter
                    }
                    line = input.readLine()
                }
                require(boundaries.all { it < lineNumber }) {
                    "A split point must be before the final line."
                }
            }
            activeWriter?.close()
            activeWriter = null
            return partNumber
        } finally {
            try { activeWriter?.close() } catch (_: Exception) {}
        }
    }

    fun previewLines(reader: Reader, centerLine: Int, radius: Int = 2): List<Pair<Int, String>> {
        require(centerLine > 0)
        val start = (centerLine - radius).coerceAtLeast(1)
        val end = centerLine + radius
        val result = mutableListOf<Pair<Int, String>>()
        BufferedReader(reader).use { input ->
            var lineNumber = 0
            var line = input.readLine()
            while (line != null && lineNumber < end) {
                lineNumber++
                if (lineNumber >= start) result += lineNumber to line
                line = input.readLine()
            }
        }
        return result
    }
}
