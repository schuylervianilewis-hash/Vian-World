package com.example.core.compose

import org.junit.Assert.assertEquals
import org.junit.Test

class AppIconsTest {
    @Test
    fun localComposeIconsBuildAsTwentyFourDpVectors() {
        val icons = listOf(
            AppIcons.Search,
            AppIcons.Add,
            AppIcons.Delete,
            AppIcons.KeyboardArrowDown,
            AppIcons.KeyboardArrowUp,
            AppIcons.Check,
            AppIcons.Close,
            AppIcons.MoreVert,
            AppIcons.Refresh,
            AppIcons.Edit,
            AppIcons.Share,
            AppIcons.DragHandle
        )

        icons.forEach { icon ->
            assertEquals(24f, icon.viewportWidth, 0f)
            assertEquals(24f, icon.viewportHeight, 0f)
            assertEquals(24f, icon.defaultWidth.value, 0f)
            assertEquals(24f, icon.defaultHeight.value, 0f)
        }
    }
}
