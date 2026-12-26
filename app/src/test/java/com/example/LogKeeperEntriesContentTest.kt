package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogKeeperEntriesContentTest {
    @Test
    fun parsesEntriesAndKeepsMultilineStackTraceTogether() {
        val raw = "[2026-12-26 10:00:00.000] [com.example] [main] [ERROR:Reader] Chapter load failed\njava.lang.IllegalStateException\n at Reader.open(Reader.kt:10)\n" +
            "[2026-12-26 10:00:01.000] [com.example:heavy] [main] [Memory] pss=1234KB"
        val entries = parseLogKeeperEntries(raw)

        assertEquals(2, entries.size)
        assertEquals("Memory", entries[0].subsystem)
        assertEquals("com.example:heavy", entries[0].process)
        assertEquals("ERROR:Reader", entries[1].subsystem)
        assertTrue(entries[1].message.contains("Reader.open"))
    }

    @Test
    fun keepsUnstructuredCrashReportVisible() {
        val raw = "=== UNCAUGHT EXCEPTION CRASH REPORT ===\nTimestamp: 2026-12-26 10:00:00.000\nStackTrace:\njava.lang.Error"
        val entries = parseLogKeeperEntries(raw)

        assertEquals(1, entries.size)
        assertEquals("Crash Report", entries[0].subsystem)
        assertTrue(entries[0].message.contains("java.lang.Error"))
    }
}
