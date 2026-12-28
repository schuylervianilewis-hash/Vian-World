package shura.home.helpers

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupHelperValidationTest {
    private fun item(id: Long) = JSONObject()
        .put("id", id)
        .put("type", 0)
        .put("left", 0)
        .put("right", 1)
        .put("top", 0)
        .put("bottom", 1)
        .put("page", 0)
        .put("package_name", "com.example.app")
        .put("activity_name", "")
        .put("class_name", "")
        .put("title", "Example")

    @Test
    fun forceStopWhitelistExportIncludesOnlyGlobalAndPerHandleKeys() {
        val payload = BackupHelper.encodeForceStopWhitelists(
            mapOf(
                "force_stop_whitelist_current" to setOf("com.example.one"),
                "handle_handle_2_force_stop_whitelist" to setOf("com.example.two"),
                "app_tracker_whitelist_current" to setOf("com.example.ignored"),
                "unrelated" to "value"
            )
        )
        assertTrue(payload.has("force_stop_whitelist_current"))
        assertTrue(payload.has("handle_handle_2_force_stop_whitelist"))
        assertTrue(!payload.has("app_tracker_whitelist_current"))
        assertTrue(!payload.has("unrelated"))
    }

    @Test
    fun forceStopWhitelistKeysAreValidatedAndLegacyBackupCanOmitField() {
        assertTrue(BackupHelper.isForceStopWhitelistKey("force_stop_whitelist_current"))
        assertTrue(BackupHelper.isForceStopWhitelistKey("handle_handle_2_force_stop_whitelist"))
        assertTrue(!BackupHelper.isForceStopWhitelistKey("handle_handle_2_app_tracker_whitelist"))
        BackupHelper.validateBackupPayload(JSONObject().put("grid_items", JSONArray()).put("config", JSONObject()))
    }

    @Test
    fun rejectsDuplicatePersistentItemIdsBeforeRestore() {
        val root = JSONObject()
            .put("grid_items", JSONArray().put(item(7L)).put(item(7L)))
            .put("config", JSONObject())

        val failure = runCatching { BackupHelper.validateBackupPayload(root) }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
    }

    @Test
    fun acceptsEmptyGridAndLegacyOptionalCollections() {
        val root = JSONObject()
            .put("grid_items", JSONArray())
            .put("config", JSONObject())

        BackupHelper.validateBackupPayload(root)
    }

    @Test
    fun validatesFolderParentIdentifiers() {
        val invalid = item(8L).put("parent_id", -4L)
        val root = JSONObject()
            .put("grid_items", JSONArray().put(invalid))
            .put("config", JSONObject())

        val failure = runCatching { BackupHelper.validateBackupPayload(root) }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
    }
}
