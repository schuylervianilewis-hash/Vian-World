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
}
