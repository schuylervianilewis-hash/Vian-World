package com.example.feature.utilities

import java.io.StringReader
import java.io.StringWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TextFileSplitterTest {
    @Test
    fun parsesAndSortsMultipleSplitPoints() {
        assertEquals(listOf(3, 8), TextFileSplitter.parseSplitAfterLines("8, 3", 10))
    }

    @Test
    fun rejectsLastLineAndDuplicateSplitPoints() {
        assertThrows(IllegalArgumentException::class.java) {
            TextFileSplitter.parseSplitAfterLines("10", 10)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TextFileSplitter.parseSplitAfterLines("3, 3", 10)
        }
    }

    @Test
    fun splitsAtSelectedLineBoundariesWithoutLoadingWholeSource() {
        val outputs = linkedMapOf<Int, StringWriter>()
        val parts = TextFileSplitter.split(
            StringReader("one\ntwo\nthree\nfour\nfive\n"),
            listOf(2, 4)
        ) { part -> StringWriter().also { outputs[part] = it } }

        assertEquals(3, parts)
        assertEquals("one\ntwo\n", outputs.getValue(1).toString())
        assertEquals("three\nfour\n", outputs.getValue(2).toString())
        assertEquals("five\n", outputs.getValue(3).toString())
    }

    @Test
    fun countsLinesAndPreviewsAroundTheSelectedBoundary() {
        assertEquals(3, TextFileSplitter.countLines(StringReader("one\\r\\ntwo\\r\\nthree")))
        assertEquals(0, TextFileSplitter.countLines(StringReader("")))
        assertEquals(
            listOf(1 to "one", 2 to "two", 3 to "three"),
            TextFileSplitter.previewLines(StringReader("one\\ntwo\\nthree\\nfour"), 2, 1)
        )
    }

    @Test
    fun normalizesCrLfInputToLfOutput() {
        val outputs = linkedMapOf<Int, StringWriter>()
        TextFileSplitter.split(StringReader("one\\r\\ntwo\\r\\n"), listOf(1)) { part ->
            StringWriter().also { outputs[part] = it }
        }
        assertEquals("one\\n", outputs.getValue(1).toString())
        assertEquals("two\\n", outputs.getValue(2).toString())
    }

    @Test
    fun rejectsNonNumericAndOutOfRangeSplitPoints() {
        assertThrows(IllegalArgumentException::class.java) {
            TextFileSplitter.parseSplitAfterLines("x", 10)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TextFileSplitter.parseSplitAfterLines("10", 10)
        }
    }

    @Test
    fun namesPartsFromOriginalFilenameAndCanUseMarkdownExtension() {
        assertEquals(
            listOf("LiteReader_Log part 1.txt", "LiteReader_Log part 2.txt"),
            TextFileSplitter.buildPartNames("LiteReader_Log.txt", 2, false)
        )
        assertEquals(
            listOf("LiteReader_Log part 1.md", "LiteReader_Log part 2.md"),
            TextFileSplitter.buildPartNames("LiteReader_Log.txt", 2, true)
        )
    }
}
