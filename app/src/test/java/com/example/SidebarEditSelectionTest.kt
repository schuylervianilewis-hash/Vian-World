package com.example

import org.junit.Assert.assertEquals
import org.junit.Test

class SidebarEditSelectionTest {
    @Test
    fun multiAddResultPreservesOrderAndUsesBatchIds() {
        assertEquals(
            listOf("app:first", "link:second", "pwa:third"),
            resolveSidebarPickerSelectionIds(
                "app:legacy-single",
                listOf("app:first", "link:second", "pwa:third")
            )
        )
    }

    @Test
    fun singleAddResultRemainsBackwardCompatible() {
        assertEquals(
            listOf("app:single"),
            resolveSidebarPickerSelectionIds("app:single", emptyList())
        )
    }

    @Test
    fun editorAddsOnlyNewNonBlankIdsAndPreservesOrder() {
        assertEquals(
            listOf("link:new", "app:next"),
            uniqueSidebarEditorAdditions(
                listOf("app:existing", "link:already"),
                listOf("link:new", "app:existing", "", "app:next", "link:new")
            )
        )
    }
}
