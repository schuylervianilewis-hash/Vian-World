package com.example.feature.element

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test

class AppsGridAddFlowTest {

    @Test
    fun appendsNewSelectionImmediatelyWithoutChangingExistingOrder() {
        val result = ElementPlacementHelper.appendAppsGridElementJson(
            """["app:one","link:two"]""",
            "system:dictionary_floating"
        )

        assertEquals(
            listOf("app:one", "link:two", "system:dictionary_floating"),
            result.toIds()
        )
    }

    @Test
    fun repeatedSelectionDoesNotCreateDuplicateEntry() {
        val result = ElementPlacementHelper.appendAppsGridElementJson(
            """["app:one","link:two"]""",
            "app:one"
        )

        assertEquals(listOf("app:one", "link:two"), result.toIds())
    }

    @Test
    fun emptyGridStartsWithSingleSelectedElement() {
        val result = ElementPlacementHelper.appendAppsGridElementJson(null, "app:first")

        assertEquals(listOf("app:first"), result.toIds())
    }

    private fun String.toIds(): List<String> {
        val array = JSONArray(this)
        return (0 until array.length()).map { array.getString(it) }
    }
}
