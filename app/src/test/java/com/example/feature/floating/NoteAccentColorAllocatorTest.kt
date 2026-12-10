package com.example.feature.floating

import com.example.core.WindowBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteAccentColorAllocatorTest {

    private fun note(id: String, timestamp: Long, color: String? = null, assigned: Boolean = false) =
        MiniAppRecoverySnapshot(
            instanceId = id,
            appType = "test_notes",
            windowBounds = WindowBounds(0, 0, 240, 240),
            payload = mutableMapOf<String, String>().apply {
                if (color != null) put(NotePersistenceCoordinator.KEY_ACCENT_COLOR, color)
                if (assigned) put(NotePersistenceCoordinator.KEY_ACCENT_COLOR_ASSIGNED, "true")
            },
            timestamp = timestamp
        )

    @Test
    fun assignsDistinctPaletteColorsInCreationOrderAndRepeatsAfterPaletteExhaustion() {
        val snapshots = (0L..6L).map { note("note_$it", it) }

        val colors = NoteAccentColorAllocator.resolveColors(snapshots)

        assertEquals(NoteAccentColorAllocator.PALETTE[0], colors["note_0"])
        assertEquals(NoteAccentColorAllocator.PALETTE[1], colors["note_1"])
        assertEquals(NoteAccentColorAllocator.PALETTE[2], colors["note_2"])
        assertEquals(NoteAccentColorAllocator.PALETTE[3], colors["note_3"])
        assertEquals(NoteAccentColorAllocator.PALETTE[4], colors["note_4"])
        assertEquals(NoteAccentColorAllocator.PALETTE[5], colors["note_5"])
        assertEquals(NoteAccentColorAllocator.PALETTE[0], colors["note_6"])
        assertEquals(6, colors.values.take(6).toSet().size)
    }

    @Test
    fun preservesPreviouslyAssignedAndCustomColorsWhileAllocatingUnassignedNotes() {
        val snapshots = listOf(
            note("custom", 1, "#F9E2AF"),
            note("legacy", 2, NotePersistenceCoordinator.DEFAULT_ACCENT_COLOR),
            note("assigned", 3, "#CBA6F7", assigned = true),
            note("legacy_2", 4, NotePersistenceCoordinator.DEFAULT_ACCENT_COLOR)
        )

        val colors = NoteAccentColorAllocator.resolveColors(snapshots)

        assertEquals("#F9E2AF", colors["custom"])
        assertEquals("#CBA6F7", colors["assigned"])
        assertEquals(NoteAccentColorAllocator.PALETTE[0], colors["legacy"])
        assertEquals(NoteAccentColorAllocator.PALETTE[1], colors["legacy_2"])
    }

    @Test
    fun ignoresNonNoteSnapshots() {
        val colors = NoteAccentColorAllocator.resolveColors(
            listOf(
                note("note", 1),
                MiniAppRecoverySnapshot("reader", "reader", timestamp = 2)
            )
        )

        assertEquals(setOf("note"), colors.keys)
        assertTrue(colors["note"] != null && colors.getValue("note") in NoteAccentColorAllocator.PALETTE)
    }

    @Test
    fun assignmentIsStableOncePersisted() {
        val initial = listOf(note("first", 1), note("second", 2))
        val firstPass = NoteAccentColorAllocator.resolveColors(initial)
        val persisted = initial.map { snapshot ->
            snapshot.copySnapshot().apply {
                payload[NotePersistenceCoordinator.KEY_ACCENT_COLOR] = firstPass.getValue(instanceId)
                payload[NotePersistenceCoordinator.KEY_ACCENT_COLOR_ASSIGNED] = "true"
            }
        }

        val secondPass = NoteAccentColorAllocator.resolveColors(persisted)

        assertEquals(firstPass, secondPass)
        assertNotEquals(secondPass["first"], secondPass["second"])
    }
}
