package com.example.feature.element

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderEditTransactionTest {
    @Test
    fun pendingChangesAreNotCommittedAndCancelDiscardsThem() {
        val transaction = FolderEditTransaction(
            folderUuid = "folder-1",
            originalFolderJson = """{"name":"Tools","customMetadata":"keep","items":["app:old"]}""",
            initialChildren = listOf("app:old")
        )

        transaction.replaceChildren(listOf("app:old", "app:new"))

        assertEquals(listOf("app:old", "app:new"), transaction.pendingChildren())
        assertNull(transaction.committedResult())

        transaction.cancel()

        assertTrue(transaction.pendingChildren().isEmpty())
        assertNull(transaction.committedResult())
    }

    @Test
    fun newlyCreatedFolderStaysPendingUntilEditorSaveAndCancelDiscardsIt() {
        val transaction = FolderEditTransaction(
            folderUuid = "new-folder",
            originalFolderJson = """{"name":"New Folder","colorHex":"#444444","items":[]}""",
            initialChildren = emptyList()
        )
        transaction.replaceChildren(listOf("app:one", "system:screenshot"))
        assertNull(transaction.committedResult())

        val committed = transaction.commit(
            name = "New Folder",
            colorHex = "#444444",
            folderStyle = 0,
            popupColumns = 3,
            popupRows = 3
        )
        assertEquals(committed, transaction.committedResult())
        assertEquals(
            listOf("app:one", "system:screenshot"),
            (0 until JSONObject(committed.substringAfter("folder:new-folder:")).getJSONArray("items").length())
                .map { JSONObject(committed.substringAfter("folder:new-folder:")).getJSONArray("items").getString(it) }
        )

        val cancelled = FolderEditTransaction(
            folderUuid = "cancelled-folder",
            originalFolderJson = """{"name":"Discard me","items":[]}""",
            initialChildren = emptyList()
        )
        cancelled.replaceChildren(listOf("app:temporary"))
        cancelled.cancel()
        assertNull(cancelled.committedResult())
        assertTrue(cancelled.pendingChildren().isEmpty())
    }

    @Test
    fun explicitCommitIncludesPendingChildrenAndPreservesUnknownMetadata() {
        val transaction = FolderEditTransaction(
            folderUuid = "folder-2",
            originalFolderJson = """{"name":"Old","customMetadata":{"keep":true},"items":["app:old"]}""",
            initialChildren = listOf("app:old")
        )
        transaction.replaceChildren(listOf("app:old", "link:new"))

        val committed = transaction.commit(
            name = "Updated",
            colorHex = "#123456",
            folderStyle = 1,
            popupColumns = 4,
            popupRows = 2
        )

        assertEquals(committed, transaction.committedResult())
        assertTrue(committed.startsWith("folder:folder-2:"))
        val json = JSONObject(committed.substringAfter("folder:folder-2:"))
        assertEquals("Updated", json.getString("name"))
        assertEquals("#123456", json.getString("colorHex"))
        assertEquals(1, json.getInt("folderStyle"))
        assertEquals(4, json.getInt("popupColumns"))
        assertEquals(2, json.getInt("popupRows"))
        assertEquals(true, json.getJSONObject("customMetadata").getBoolean("keep"))
        assertEquals(
            listOf("app:old", "link:new"),
            (0 until json.getJSONArray("items").length()).map { json.getJSONArray("items").getString(it) }
        )
    }
    @Test
    fun explicitCommitPreservesNestedFolderLinkAndPwaChildrenInOrder() {
        val children = listOf(
            "app:com.example.one",
            """link:link-1:{"url":"https://example.com","label":"Example"}""",
            "pwa:pwa-1",
            """folder:nested-1:{"name":"Nested","items":["app:child"]}"""
        )
        val transaction = FolderEditTransaction(
            folderUuid = "mixed-folder",
            originalFolderJson = """{"name":"Mixed","customMetadata":{"preserve":true},"items":[]}""",
            initialChildren = children
        )

        val committed = transaction.commit(
            name = "Mixed Updated",
            colorHex = "#444444",
            folderStyle = 0,
            popupColumns = 3,
            popupRows = 3
        )
        val json = JSONObject(committed.substringAfter("folder:mixed-folder:"))
        val restoredChildren = (0 until json.getJSONArray("items").length())
            .map { json.getJSONArray("items").getString(it) }

        assertEquals(children, restoredChildren)
        assertEquals(true, json.getJSONObject("customMetadata").getBoolean("preserve"))
    }

}
