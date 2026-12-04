package com.example.feature.element

import com.example.feature.sidebar.GridWidgetItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HybridGridPlacementMathTest {

    @Test
    fun threeColumnGridWrapsToNextRowInsteadOfCreatingFourthColumn() {
        val occupied = listOf(
            GridWidgetItem(id = "one", cols = 1, rows = 1, x = 0, y = 0),
            GridWidgetItem(id = "two", cols = 1, rows = 1, x = 1, y = 0),
            GridWidgetItem(id = "three", cols = 1, rows = 1, x = 2, y = 0)
        )

        assertEquals(0 to 1, ElementPlacementHelper.findFirstAvailablePosition(occupied, 3, 1, 1))
    }

    @Test
    fun widerElementMustFitWithinConfiguredColumns() {
        val occupied = listOf(
            GridWidgetItem(id = "left", cols = 1, rows = 1, x = 0, y = 0),
            GridWidgetItem(id = "right", cols = 1, rows = 1, x = 2, y = 0)
        )

        assertEquals(0 to 1, ElementPlacementHelper.findFirstAvailablePosition(occupied, 3, 2, 1))
    }

    @Test
    fun invalidOrZeroColumnCountIsSafelyClampedToOne() {
        assertEquals(0 to 0, ElementPlacementHelper.findFirstAvailablePosition(emptyList(), 0, 0, 0))
    }

    @Test
    fun legacyFourthColumnItemIsReflowedInsideThreeColumnGrid() {
        val oldItems = listOf(
            GridWidgetItem(id = "one", cols = 1, rows = 1, x = 0, y = 0),
            GridWidgetItem(id = "two", cols = 1, rows = 1, x = 1, y = 0),
            GridWidgetItem(id = "three", cols = 1, rows = 1, x = 2, y = 0),
            GridWidgetItem(id = "legacy-fourth", cols = 1, rows = 1, x = 3, y = 0)
        )

        val normalized = ElementPlacementHelper.normalizeItemsToColumns(oldItems, 3)

        assertEquals(listOf(0 to 0, 1 to 0, 2 to 0, 0 to 1), normalized.map { it.x to it.y })
        assertEquals(oldItems.map { it.id }, normalized.map { it.id })
        assertEquals(true, normalized.all { it.x >= 0 && it.x + it.cols <= 3 })
    }

    @Test
    fun existingOverlapsAreSeparatedWithoutDroppingItems() {
        val oldItems = listOf(
            GridWidgetItem(id = "first", cols = 1, rows = 1, x = 0, y = 0),
            GridWidgetItem(id = "second", cols = 1, rows = 1, x = 0, y = 0)
        )

        val normalized = ElementPlacementHelper.normalizeItemsToColumns(oldItems, 3)

        assertEquals(listOf(0 to 0, 1 to 0), normalized.map { it.x to it.y })
        assertEquals(oldItems.map { it.id }, normalized.map { it.id })
    }

    @Test
    fun fullSearchWindowReturnsNoPlacementRatherThanOverlapping() {
        val occupied = (0 until 1000).map { row ->
            GridWidgetItem(id = "row-$row", cols = 1, rows = 1, x = 0, y = row)
        }

        assertNull(ElementPlacementHelper.findFirstAvailablePosition(occupied, 1, 1, 1))
    }
}
