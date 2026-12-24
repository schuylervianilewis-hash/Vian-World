package com.example.feature.element

import android.content.Context
import android.content.Intent
import com.example.core.LogKeeper
import com.example.feature.sidebar.GridWidgetItem
import com.example.loadHybridLocalItems
import com.example.saveHybridItems

/**
 * ElementPlacementHelper: Centralized placement engine supporting continuous
 * fast-adding of elements (Apps, Actions, Links) without dismissing the picker.
 */
object ElementPlacementHelper {

    private const val TAG = "ElementPlacementHelper"

    fun assignInstanceIfNote(id: String): String {
        if (id == "system:test_notes") {
            return "system:test_notes:note_${System.currentTimeMillis() % 1000000}_${java.util.UUID.randomUUID().toString().take(4)}"
        }
        return SidebarElementInstanceId.create(id)
    }

    /**
     * Appends an element to the selected Apps Grid immediately. The editor's
     * existing preference key and legacy primary-container mirror are retained.
     */
    fun addElementToAppsGrid(
        context: Context,
        pageId: String,
        elementId: String,
        containerId: String = "sidebar"
    ): Boolean {
        if (pageId.isBlank() || elementId.isBlank()) return false
        if (SidebarElementInstanceId.isAlreadyUnique(elementId) &&
            com.example.core.SidebarElementLockStore.containsLockedElementBlocking(context, elementId)
        ) {
            LogKeeper.writeLog(TAG, "Apps Grid add blocked for locked element $elementId")
            return false
        }
        val targetElementId = assignInstanceIfNote(elementId)
        return try {
            val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
            val prefKey = "sidebar_apps_${containerId}_${pageId}"
            val isDefaultContainer = containerId == "sidebar" ||
                containerId == "handle_1_swipe_left" || containerId == "handle_1"
            val cleanHandleId = com.example.core.PageManager.getCleanHandleId(containerId)
            val existingJson = prefs.getString(prefKey, null)
                ?: prefs.getString("sidebar_apps_${cleanHandleId}_${pageId}", null)
                ?: if (isDefaultContainer) {
                    prefs.getString("sidebar_apps_${pageId}", null)
                        ?: prefs.getString("sidebar_apps", null)
                } else null
            val updatedJson = appendAppsGridElementJson(existingJson, targetElementId)

            val editor = prefs.edit().putString(prefKey, updatedJson)
            if (isDefaultContainer) {
                editor.putString("sidebar_apps_${pageId}", updatedJson)
            }
            if (!editor.commit()) {
                LogKeeper.writeLog(TAG, "Apps Grid fast-add persistence failed for $targetElementId on $pageId/$containerId")
                return false
            }

            com.example.core.OverlaySyncManager.syncString(context, prefKey, updatedJson)
            if (isDefaultContainer) {
                com.example.core.OverlaySyncManager.syncString(context, "sidebar_apps_${pageId}", updatedJson)
            }
            LogKeeper.writeLog(TAG, "Apps Grid fast-add: added $targetElementId to $pageId in container $containerId")
            true
        } catch (e: Exception) {
            LogKeeper.writeLog(TAG, "Apps Grid fast-add error for $targetElementId in $containerId: ${e.message}")
            false
        }
    }

    internal fun appendAppsGridElementJson(existingJson: String?, elementId: String): String {
        val items = if (existingJson.isNullOrBlank()) {
            org.json.JSONArray()
        } else {
            org.json.JSONArray(existingJson)
        }
        for (index in 0 until items.length()) {
            if (items.optString(index) == elementId) return items.toString()
        }
        items.put(elementId)
        return items.toString()
    }

    fun addElementToHybridGrid(
        context: Context,
        pageId: String,
        elementId: String,
        cols: Int = 1,
        rows: Int = 1,
        containerId: String = "sidebar"
    ): Boolean {
        if (pageId.isBlank() || elementId.isBlank()) return false
        if (SidebarElementInstanceId.isAlreadyUnique(elementId) &&
            com.example.core.SidebarElementLockStore.containsLockedElementBlocking(context, elementId)
        ) {
            LogKeeper.writeLog(TAG, "Hybrid Grid add blocked for locked element $elementId")
            return false
        }
        val targetElementId = assignInstanceIfNote(elementId)
        return try {
            val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
            val parsedItems = loadHybridLocalItems(prefs, pageId, containerId).toMutableList()
            // SidebarPage.gridColumns is authoritative. The previous handle preference
            // key did not match the key written by page settings and defaulted to four.
            val totalCols = resolveHybridGridColumns(prefs, pageId, containerId)
            val effectiveCols = cols.coerceAtLeast(1).coerceAtMost(totalCols)
            val placement = findFirstAvailablePosition(parsedItems, totalCols, effectiveCols, rows)
                ?: run {
                    LogKeeper.writeLog(TAG, "Fast-add failed: no free grid position for $elementId on $pageId ($totalCols columns)")
                    return false
                }
            val targetX = placement.first
            val targetY = placement.second

            parsedItems.add(
                GridWidgetItem(
                    id = targetElementId,
                    cols = effectiveCols,
                    rows = rows,
                    x = targetX,
                    y = targetY
                )
            )
            saveHybridItems(prefs, pageId, parsedItems, context, containerId)
            LogKeeper.writeLog(TAG, "Fast-add: added $elementId to $pageId in container $containerId at ($targetX, $targetY)")

            val intent = Intent("ELEMENT_ADDED_TO_HYBRID").apply {
                putExtra("PAGE_ID", pageId)
                putExtra("CONTAINER_ID", containerId)
                setPackage(context.packageName)
            }
            context.sendBroadcast(intent)
            true
        } catch (e: Exception) {
            LogKeeper.writeLog(TAG, "Fast-add error for $elementId in $containerId: ${e.message}")
            false
        }
    }

    internal fun resolveHybridGridColumns(
        prefs: android.content.SharedPreferences,
        pageId: String,
        containerId: String
    ): Int {
        // Match HybridGridPageView.getGridColsPrefKey() exactly. The editor writes the
        // isolated handle key, while older builds may have used the shorter handle key
        // or the legacy page key. The previous fast-add path skipped the shorter key.
        val isolatedKey = "handle_${containerId}_hybrid_grid_cols_$pageId"
        if (prefs.contains(isolatedKey)) return prefs.getInt(isolatedKey, 3).coerceAtLeast(1)

        if (containerId.startsWith("handle_")) {
            val alternateKey = "${containerId}_hybrid_grid_cols_$pageId"
            if (prefs.contains(alternateKey)) {
                val columns = prefs.getInt(alternateKey, 3).coerceAtLeast(1)
                prefs.edit().putInt(isolatedKey, columns).apply()
                return columns
            }
        }

        val legacyKey = "hybrid_grid_cols_$pageId"
        if (prefs.contains(legacyKey) &&
            (containerId == "sidebar" || containerId == "handle_1_swipe_left" || containerId == "handle_1")
        ) {
            val columns = prefs.getInt(legacyKey, 3).coerceAtLeast(1)
            prefs.edit().putInt(isolatedKey, columns).apply()
            return columns
        }

        // The renderer uses the same preference key with a default of three.
        // Match that exact fallback instead of reading a possibly stale page-model copy.
        return 3
    }

    internal fun findFirstAvailablePosition(
        items: List<GridWidgetItem>,
        totalColumns: Int,
        requestedColumns: Int,
        requestedRows: Int
    ): Pair<Int, Int>? {
        val columns = totalColumns.coerceAtLeast(1)
        val itemColumns = requestedColumns.coerceAtLeast(1).coerceAtMost(columns)
        val itemRows = requestedRows.coerceAtLeast(1)
        for (y in 0 until 1000) {
            for (x in 0..(columns - itemColumns)) {
                val overlaps = items.any { item ->
                    x < item.x + item.cols && x + itemColumns > item.x &&
                        y < item.y + item.rows && y + itemRows > item.y
                }
                if (!overlaps) return x to y
            }
        }
        return null
    }

    internal fun normalizeItemsToColumns(
        items: List<GridWidgetItem>,
        totalColumns: Int
    ): List<GridWidgetItem> {
        val columns = totalColumns.coerceAtLeast(1)
        val normalized = mutableListOf<GridWidgetItem>()
        for (item in items) {
            val itemColumns = item.cols.coerceAtLeast(1).coerceAtMost(columns)
            val itemRows = item.rows.coerceAtLeast(1)
            val existingPositionIsValid = item.x >= 0 && item.y >= 0 &&
                item.x + itemColumns <= columns &&
                normalized.none { placed ->
                    item.x < placed.x + placed.cols && item.x + itemColumns > placed.x &&
                        item.y < placed.y + placed.rows && item.y + itemRows > placed.y
                }
            val position = if (existingPositionIsValid) {
                item.x to item.y
            } else {
                findFirstAvailablePosition(normalized, columns, itemColumns, itemRows)
                    ?: return items
            }
            normalized.add(
                item.copy(
                    cols = itemColumns,
                    rows = itemRows,
                    x = position.first,
                    y = position.second
                )
            )
        }
        return normalized
    }

    /**
     * Finds any orphaned elements stored under the legacy "sidebar" scope (hybrid_grid_$pageId)
     * that are missing in the container-isolated scope (handle_${containerId}_hybrid_grid_$pageId).
     */
    fun findOrphanedLegacyElements(
        prefs: android.content.SharedPreferences,
        pageId: String,
        containerId: String
    ): List<GridWidgetItem> {
        if (containerId == "sidebar") return emptyList()
        val legacyKey = "hybrid_grid_$pageId"
        if (!prefs.contains(legacyKey)) return emptyList()
        val legacyJson = prefs.getString(legacyKey, null) ?: return emptyList()
        val legacyItems = com.example.parseHybridItems(legacyJson)
        val containerItems = loadHybridLocalItems(prefs, pageId, containerId)
        val containerElementIds = containerItems.map { it.id }.toSet()
        return legacyItems.filter { it.id !in containerElementIds }
    }

    /**
     * Recovers orphaned elements from legacy scope into container-isolated scope without creating duplicates.
     * Preserves the original legacy data in SharedPreferences.
     */
    fun recoverOrphanedLegacyElements(
        prefs: android.content.SharedPreferences,
        pageId: String,
        containerId: String,
        context: Context? = null
    ): List<GridWidgetItem> {
        val orphans = findOrphanedLegacyElements(prefs, pageId, containerId)
        if (orphans.isEmpty()) return emptyList()

        val currentItems = loadHybridLocalItems(prefs, pageId, containerId).toMutableList()
        val totalCols = resolveHybridGridColumns(prefs, pageId, containerId)

        val recoveredList = mutableListOf<GridWidgetItem>()
        for (orphan in orphans) {
            val effectiveCols = orphan.cols.coerceAtLeast(1).coerceAtMost(totalCols)
            val placement = findFirstAvailablePosition(currentItems, totalCols, effectiveCols, orphan.rows)
            if (placement == null) {
                LogKeeper.writeLog(TAG, "Could not recover orphaned element ${orphan.id}: no free position in $totalCols columns")
                continue
            }
            val targetX = placement.first
            val targetY = placement.second
            val placed = orphan.copy(cols = effectiveCols, x = targetX, y = targetY)
            currentItems.add(placed)
            recoveredList.add(placed)
            LogKeeper.writeLog(TAG, "Recovered orphaned element ${orphan.id} into container $containerId page $pageId at ($targetX, $targetY)")
        }
        saveHybridItems(prefs, pageId, currentItems, context, containerId)
        return recoveredList
    }
}
