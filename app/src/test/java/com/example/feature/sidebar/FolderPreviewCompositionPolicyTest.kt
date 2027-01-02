package com.example.feature.sidebar

import org.junit.Assert.assertEquals
import org.junit.Test

class FolderPreviewCompositionPolicyTest {
    @Test
    fun gridStyleLoadsOnlyIconsThatCanBeDrawn() {
        assertEquals(4, folderPreviewChildLimit(0))
        assertEquals(4, folderPreviewChildLimit(2))
    }

    @Test
    fun stackStyleLoadsOnlyItsTwoVisibleCards() {
        assertEquals(2, folderPreviewChildLimit(1))
    }
}
