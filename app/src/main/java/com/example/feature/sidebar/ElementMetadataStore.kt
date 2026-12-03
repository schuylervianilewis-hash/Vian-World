package com.example.feature.sidebar

import android.content.Context
import android.content.pm.PackageManager
import com.example.core.IconCacheManager
import com.example.core.LogKeeper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

data class ElementMetadata(
    val id: String,          // Unique element ID (e.g. "app:com.android.chrome" or "link:uuid")
    val type: String,        // "app" or "link"
    val target: String,      // Package name for apps, or URL for links
    val label: String,       // Display label
    val iconPath: String,    // Absolute path to compact WebP icon on disk
    val browserPackage: String? = null, // Custom Tab browser package
    val account: String? = null         // Optional account configuration (extensible)
) {
    fun toJson(): JSONObject {
        return JSONObject().apply {
            put("id", id)
            put("type", type)
            put("target", target)
            put("label", label)
            put("iconPath", iconPath)
            if (!browserPackage.isNullOrEmpty()) {
                put("browserPackage", browserPackage)
            }
            if (!account.isNullOrEmpty()) {
                put("account", account)
            }
        }
    }

    companion object {
        fun fromJson(jsonStr: String): ElementMetadata? {
            return try {
                val obj = JSONObject(jsonStr)
                ElementMetadata(
                    id = obj.getString("id"),
                    type = obj.getString("type"),
                    target = obj.getString("target"),
                    label = obj.getString("label"),
                    iconPath = obj.optString("iconPath", ""),
                    browserPackage = if (obj.has("browserPackage")) obj.optString("browserPackage", null) else null,
                    account = if (obj.has("account")) obj.optString("account", null) else null
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}

data class FaviconRefreshResult(val attempted: Int, val updated: Int)

object ElementMetadataStore {
    private const val TAG = "ElementMetadataStore"
    private const val PREFS_NAME = "FloatingReaderPrefs"
    private const val PREF_KEY_PREFIX = "elem_meta_"
    private const val MIGRATION_KEY = "element_metadata_migrated_v3"
    private const val CUSTOM_LINK_ICON_IDS_KEY = "link_custom_icon_uuids"
    private const val SAVED_LINK_METADATA_MAIN_SYNC_KEY = "saved_link_metadata_main_sync_v1"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val FAVICON_RETRY_INTERVAL_MS = 6 * 60 * 60 * 1000L
    private val pendingFaviconRequests = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun tryBeginFaviconFetch(context: Context, uuid: String, url: String, force: Boolean = false): Boolean {
        val requestKey = "$uuid|$url"
        if (!pendingFaviconRequests.add(requestKey)) return false
        val safeUuid = uuid.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val prefsKey = "link_favicon_last_attempt_${safeUuid}_${url.hashCode()}"
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val lastAttempt = prefs.getLong(prefsKey, 0L)
        if (!force && lastAttempt > 0L && now - lastAttempt < FAVICON_RETRY_INTERVAL_MS) {
            pendingFaviconRequests.remove(requestKey)
            return false
        }
        prefs.edit().putLong(prefsKey, now).apply()
        return true
    }

    fun finishFaviconFetch(uuid: String, url: String) {
        pendingFaviconRequests.remove("$uuid|$url")
    }

    fun isCustomLinkIcon(
        context: Context,
        uuid: String,
        metadata: ElementMetadata? = get(context, "link:$uuid")
    ): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val marked = prefs.getStringSet(CUSTOM_LINK_ICON_IDS_KEY, emptySet())?.contains(uuid) == true
        val customFile = IconCacheManager.getCustomIconFile(context, "link:$uuid")
        val hasUsableCustomFile = hasUsableCustomLinkIcon(context, uuid)

        // A marker can survive backup/restore or a failed custom-icon write after its
        // file has disappeared. Treating that stale marker as authoritative suppresses
        // the site's saved favicon and prevents automatic recovery in Sidebar grids.
        if (marked && hasUsableCustomFile) return true
        if (shouldClearStaleCustomLinkIconMarker(marked, hasUsableCustomFile)) {
            setCustomLinkIcon(context, uuid, false)
        }
        if (hasUsableCustomFile) return true

        val path = metadata?.iconPath?.takeIf { it.isNotBlank() } ?: return false
        val candidate = File(path)
        val isCustomLocation = candidate.name == customFile.name &&
            candidate.parentFile?.name == "custom_icons"
        if (isCustomLocation && hasUsableCustomFile) {
            setCustomLinkIcon(context, uuid, true)
            return true
        }
        return false
    }

    internal fun shouldClearStaleCustomLinkIconMarker(
        markerPresent: Boolean,
        hasUsableCustomFile: Boolean
    ): Boolean = markerPresent && !hasUsableCustomFile

    fun hasUsableCustomLinkIcon(context: Context, uuid: String): Boolean {
        val file = IconCacheManager.getCustomIconFile(context, "link:$uuid")
        if (!file.isFile || file.length() <= 0L) return false
        val bitmap = IconCacheManager.decodeIconFileForDisplay(context, file) ?: return false
        bitmap.recycle()
        return true
    }

    fun setCustomLinkIcon(context: Context, uuid: String, isCustom: Boolean) {
        if (uuid.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ids = (prefs.getStringSet(CUSTOM_LINK_ICON_IDS_KEY, emptySet()) ?: emptySet()).toMutableSet()
        val changed = if (isCustom) ids.add(uuid) else ids.remove(uuid)
        if (changed) com.example.core.OverlaySyncManager.syncStringSetQuietly(context, CUSTOM_LINK_ICON_IDS_KEY, ids, PREFS_NAME)
    }

    fun clearCustomLinkIconMarkers(context: Context) {
        com.example.core.OverlaySyncManager.syncRemoveQuietly(context, CUSTOM_LINK_ICON_IDS_KEY, PREFS_NAME)
    }

    suspend fun refreshSiteFavicons(
        context: Context,
        onlyMissing: Boolean = false
    ): FaviconRefreshResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val links = getAllSavedLinks(appContext).filter { link ->
            val uuid = link.id.removePrefix("link:").substringBefore(":")
            uuid.isNotBlank() && link.target.isNotBlank() &&
                !isCustomLinkIcon(appContext, uuid, link) &&
                (!onlyMissing || !isUsableIconFile(appContext, link.iconPath))
        }
        val semaphore = Semaphore(3)
        val updated = coroutineScope {
            links.map { link ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val uuid = link.id.removePrefix("link:").substringBefore(":")
                        val url = link.target
                        if (!tryBeginFaviconFetch(appContext, uuid, url, force = true)) {
                            return@withPermit false
                        }
                        try {
                            val current = get(appContext, link.id)
                            if (current == null || current.target != url ||
                                isCustomLinkIcon(appContext, uuid, current)
                            ) return@withPermit false

                            val downloaded = com.example.core.FaviconFetcher.fetchAndCacheSiteIcon(
                                appContext, uuid, url, forceNewFile = true
                            ) ?: return@withPermit false

                            val latest = get(appContext, link.id)
                            if (latest == null || latest.target != url ||
                                isCustomLinkIcon(appContext, uuid, latest)
                            ) {
                                File(downloaded).delete()
                                return@withPermit false
                            }

                            val previousPath = latest.iconPath
                            save(appContext, latest.copy(iconPath = downloaded))
                            IconCacheManager.evictLinkIcon(uuid)
                            if (previousPath != downloaded && isSiteFaviconPath(appContext, uuid, previousPath)) {
                                File(previousPath).delete()
                            }
                            appContext.sendBroadcast(android.content.Intent("com.example.UPDATE_SIDEBAR_ICONS").apply {
                                putExtra("item_id", link.id)
                                setPackage(appContext.packageName)
                            })
                            true
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            val host = runCatching { java.net.URI(url).host }.getOrNull() ?: "unknown"
                            LogKeeper.writeLog(TAG, "Manual favicon refresh failed for host=$host (${e.javaClass.simpleName})")
                            false
                        } finally {
                            finishFaviconFetch(uuid, url)
                        }
                    }
                }
            }.awaitAll()
        }.count { it }
        FaviconRefreshResult(attempted = links.size, updated = updated)
    }

    fun scheduleMissingSiteFaviconRecovery(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            runCatching { refreshSiteFavicons(appContext, onlyMissing = true) }
                .onFailure { LogKeeper.writeLog(TAG, "Post-restore favicon recovery failed (${it.javaClass.simpleName})") }
        }
    }

    private fun isUsableIconFile(context: Context, path: String): Boolean {
        if (path.isBlank()) return false
        val file = File(path)
        if (!file.isFile || file.length() <= 0L) return false
        val bitmap = IconCacheManager.decodeIconFileForDisplay(context, file) ?: return false
        bitmap.recycle()
        return true
    }

    private fun isSiteFaviconPath(context: Context, uuid: String, path: String): Boolean {
        if (path.isBlank()) return false
        val safeUuid = uuid.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val prefix = File(IconCacheManager.getCacheDir(context), "link_${safeUuid}_site_").absolutePath
        return path.startsWith(prefix)
    }

    fun get(context: Context, id: String): ElementMetadata? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        
        // 1. Exact ID lookup
        val exactJson = prefs.getString(PREF_KEY_PREFIX + id, null)
        if (exactJson != null) {
            val meta = ElementMetadata.fromJson(exactJson)
            if (meta != null) return meta
        }

        // 2. Canonical app prefix lookup: app:package
        if (id.startsWith("app:")) {
            val pkg = id.substringAfter("app:").substringBefore(":")
            val appJson = prefs.getString(PREF_KEY_PREFIX + "app:$pkg", null)
            if (appJson != null) {
                val meta = ElementMetadata.fromJson(appJson)
                if (meta != null) return meta
            }
        }

        // 3. Canonical link prefix lookup: link:uuid
        if (id.startsWith("link:")) {
            val parts = id.split(":", limit = 3)
            val uuid = if (parts.size >= 2) parts[1] else ""
            if (uuid.isNotEmpty()) {
                val linkJson = prefs.getString(PREF_KEY_PREFIX + "link:$uuid", null)
                if (linkJson != null) {
                    val meta = ElementMetadata.fromJson(linkJson)
                    if (meta != null) return meta
                }
            }
            // Parse inline JSON if legacy link payload
            if (parts.size >= 3) {
                try {
                    val obj = JSONObject(parts[2])
                    val url = obj.optString("url", "https://")
                    val label = obj.optString("label", "Link")
                    val iconPath = obj.optString("iconPath", "")
                    val browserPackage = if (obj.has("browserPackage") && !obj.isNull("browserPackage")) obj.getString("browserPackage") else null
                    val account = if (obj.has("account") && !obj.isNull("account")) obj.getString("account") else null
                    val meta = ElementMetadata(
                        id = if (uuid.isNotEmpty()) "link:$uuid" else id,
                        type = "link",
                        target = url,
                        label = label,
                        iconPath = iconPath,
                        browserPackage = browserPackage,
                        account = account
                    )
                    save(context, meta)
                    return meta
                } catch (e: Exception) {
                    LogKeeper.writeLog(TAG, "Error parsing inline link data: ${e.message}")
                }
            }
        }

        // 4. Canonical PWA prefix lookup: pwa:pwaId
        if (id.startsWith("pwa:")) {
            val pwaId = id.substringAfter("pwa:").substringBefore(":")
            if (pwaId.isNotEmpty()) {
                val pwaJson = prefs.getString(PREF_KEY_PREFIX + "pwa:$pwaId", null)
                if (pwaJson != null) {
                    val meta = ElementMetadata.fromJson(pwaJson)
                    if (meta != null) return meta
                }
            }
        }

        return null
    }

    fun save(context: Context, metadata: ElementMetadata) {
        val jsonStr = metadata.toJson().toString()
        val keys = linkedSetOf(PREF_KEY_PREFIX + metadata.id)

        // Element metadata is read by both Main and :heavy. SharedPreferences are
        // process-cached, so a local apply() leaves the other process with stale data.
        // Use the existing preference bridge to persist locally and synchronize the
        // canonical lookup key across the process boundary.
        if (metadata.type == "app") {
            keys.add(PREF_KEY_PREFIX + "app:${metadata.target}")
        } else if (metadata.type == "link") {
            val uuid = metadata.id.substringAfter("link:").substringBefore(":")
            if (uuid.isNotEmpty()) keys.add(PREF_KEY_PREFIX + "link:$uuid")
        } else if (metadata.type == "pwa") {
            val pwaId = metadata.id.substringAfter("pwa:").substringBefore(":")
            if (pwaId.isNotEmpty()) keys.add(PREF_KEY_PREFIX + "pwa:$pwaId")
        }

        keys.forEach { key ->
            com.example.core.OverlaySyncManager.syncStringQuietly(context, key, jsonStr, PREFS_NAME)
        }
    }

    fun savePwaElement(
        context: Context,
        pwaId: String,
        name: String,
        iconPath: String? = null
    ): ElementMetadata {
        val elementId = "pwa:$pwaId"
        val metadata = ElementMetadata(
            id = elementId,
            type = "pwa",
            target = pwaId,
            label = name,
            iconPath = iconPath ?: ""
        )
        save(context, metadata)
        return metadata
    }

    fun saveAppElement(context: Context, packageName: String, label: String, elementId: String = "app:$packageName"): ElementMetadata {
        val iconPath = IconCacheManager.captureAndSavePackageIcon(context, packageName) ?: ""
        val metadata = ElementMetadata(
            id = elementId,
            type = "app",
            target = packageName,
            label = label,
            iconPath = iconPath
        )
        save(context, metadata)
        return metadata
    }

    fun saveLinkElement(
        context: Context,
        uuid: String,
        url: String,
        label: String,
        elementId: String = "link:$uuid",
        iconPath: String? = null,
        browserPackage: String? = null,
        account: String? = null,
        resetCustomIcon: Boolean = false
    ): ElementMetadata {
        val previous = get(context, elementId)
        val safeUuid = uuid.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val legacyFile = File(IconCacheManager.getCacheDir(context), "link_$safeUuid.webp")
        val suppliedPath = iconPath?.takeIf { it.isNotBlank() }
        val customFile = IconCacheManager.getCustomIconFile(context, "link:$uuid")
        val suppliedIsCustom = suppliedPath != null && customFile.isFile && customFile.length() > 0L && runCatching {
            File(suppliedPath).canonicalFile == customFile.canonicalFile
        }.getOrDefault(false)
        val restoredCustomExists = suppliedPath.isNullOrEmpty() && customFile.isFile && customFile.length() > 0L
        val customPath = when {
            suppliedIsCustom -> suppliedPath
            restoredCustomExists -> customFile.absolutePath
            else -> null
        }
        val isLegacy = suppliedPath != null && runCatching {
            File(suppliedPath).canonicalFile == legacyFile.canonicalFile
        }.getOrDefault(false)
        val urlChanged = previous != null && previous.target != url
        val previousWasCustom = !resetCustomIcon && isCustomLinkIcon(context, uuid, previous)
        val suppliedFileMissing = suppliedPath != null && !File(suppliedPath).isFile
        val shouldFetch = customPath == null && !previousWasCustom &&
            (suppliedPath.isNullOrEmpty() || isLegacy || suppliedFileMissing || urlChanged)
        val finalPath = customPath ?: if (shouldFetch) "" else suppliedPath.orEmpty()

        when {
            customPath != null -> setCustomLinkIcon(context, uuid, true)
            resetCustomIcon -> setCustomLinkIcon(context, uuid, false)
            previousWasCustom -> setCustomLinkIcon(context, uuid, true)
        }

        if (shouldFetch) {
            previous?.iconPath?.takeIf { it.isNotBlank() }?.let { old ->
                if (old.contains("_site_") || isLegacy || (urlChanged && !previousWasCustom)) File(old).delete()
            }
            legacyFile.delete()
        }

        val metadata = ElementMetadata(elementId, "link", url, label, finalPath, browserPackage, account)
        IconCacheManager.evictLinkIcon(uuid)
        IconCacheManager.evictCustomIcon("link:$uuid")
        save(context, metadata)
        addSavedLinkId(context, uuid)

        if (shouldFetch && tryBeginFaviconFetch(context, uuid, url, force = true)) {
            val appContext = context.applicationContext
            scope.launch {
                try {
                    val path = com.example.core.FaviconFetcher.fetchAndCacheSiteIcon(appContext, uuid, url)
                    if (!path.isNullOrEmpty()) {
                        val current = get(appContext, elementId)
                        if (current != null && current.target == url && current.iconPath.isBlank()) {
                            save(appContext, current.copy(iconPath = path))
                            IconCacheManager.evictLinkIcon(uuid)
                            appContext.sendBroadcast(android.content.Intent("com.example.UPDATE_SIDEBAR_ICONS").apply {
                                putExtra("item_id", elementId)
                                setPackage(appContext.packageName)
                            })
                        } else File(path).delete()
                    }
                } catch (e: Exception) {
                    LogKeeper.writeLog(TAG, "Favicon fetch failed for $url: ${e.message}")
                } finally {
                    finishFaviconFetch(uuid, url)
                }
            }
        }
        return metadata
    }

    fun getSavedLinkIds(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString("saved_link_uuids", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val u = arr.optString(i)
                if (!u.isNullOrEmpty() && !list.contains(u)) {
                    list.add(u)
                }
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addSavedLinkId(context: Context, uuid: String) {
        if (uuid.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = getSavedLinkIds(context).toMutableList()
        if (!existing.contains(uuid)) {
            existing.add(0, uuid)
            val arr = JSONArray()
            existing.forEach { arr.put(it) }
            com.example.core.OverlaySyncManager.syncStringQuietly(context, "saved_link_uuids", arr.toString(), PREFS_NAME)
        }
    }

    fun removeSavedLinkId(context: Context, uuid: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = getSavedLinkIds(context).toMutableList()
        if (existing.remove(uuid)) {
            val arr = JSONArray()
            existing.forEach { arr.put(it) }
            com.example.core.OverlaySyncManager.syncStringQuietly(context, "saved_link_uuids", arr.toString(), PREFS_NAME)
        }
        remove(context, "link:$uuid")
        setCustomLinkIcon(context, uuid, false)
        IconCacheManager.deleteLinkIconFiles(context, uuid)
    }

    /**
     * One-time migration for links created before metadata was bridged between Main and :heavy.
     * LinkPickerActivity runs in :heavy, while the resident Home Grid can run in Main; each
     * process has its own SharedPreferences cache even though the backing file is shared.
     */
    fun syncSavedLinkMetadataToMain(context: Context) {
        if (!LogKeeper.getProcessName(context).endsWith(":heavy")) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(SAVED_LINK_METADATA_MAIN_SYNC_KEY, false)) return

        val savedIds = getSavedLinkIds(context)
        val links = getAllSavedLinks(context)
        links.forEach { link ->
            val json = link.toJson().toString()
            val uuid = link.id.removePrefix("link:").substringBefore(":")
            val keys = linkedSetOf(PREF_KEY_PREFIX + link.id)
            if (uuid.isNotBlank()) keys.add(PREF_KEY_PREFIX + "link:$uuid")
            keys.forEach { key ->
                com.example.core.OverlaySyncManager.syncStringQuietly(context, key, json, PREFS_NAME)
            }
        }

        val savedIdsJson = JSONArray().apply { savedIds.forEach { put(it) } }.toString()
        com.example.core.OverlaySyncManager.syncStringQuietly(
            context, "saved_link_uuids", savedIdsJson, PREFS_NAME
        )
        val customMarkers = prefs.getStringSet(CUSTOM_LINK_ICON_IDS_KEY, emptySet()).orEmpty()
        if (customMarkers.isNotEmpty()) {
            com.example.core.OverlaySyncManager.syncStringSetQuietly(
                context, CUSTOM_LINK_ICON_IDS_KEY, customMarkers, PREFS_NAME
            )
        }

        prefs.edit().putBoolean(SAVED_LINK_METADATA_MAIN_SYNC_KEY, true).apply()
        context.sendBroadcast(
            android.content.Intent("com.example.UPDATE_SIDEBAR_ICONS").setPackage(context.packageName)
        )
        LogKeeper.writeLog(
            "LinkMetadata",
            "Completed one-time Main-process sync for ${links.size} saved links"
        )
    }

    fun getAllSavedLinks(context: Context): List<ElementMetadata> {
        val ids = getSavedLinkIds(context)
        val results = mutableListOf<ElementMetadata>()
        for (uuid in ids) {
            val meta = get(context, "link:$uuid")
            if (meta != null) {
                val customFile = IconCacheManager.getCustomIconFile(context, "link:$uuid")
                val isCustom = isCustomLinkIcon(context, uuid, meta)
                val normalizedMeta = when {
                    isCustom && customFile.isFile && customFile.length() > 0L ->
                        meta.copy(iconPath = customFile.absolutePath)
                    isCustom -> meta.copy(iconPath = "")
                    IconCacheManager.isLegacyLinkIconPath(context, uuid, meta.iconPath) ->
                        meta.copy(iconPath = "")
                    else -> meta
                }
                val displayMeta = normalizedMeta
                results.add(displayMeta)
            }
        }
        return results
    }

    fun remove(context: Context, id: String) {
        val keys = linkedSetOf(PREF_KEY_PREFIX + id)
        if (id.startsWith("app:")) {
            val pkg = id.substringAfter("app:").substringBefore(":")
            keys.add(PREF_KEY_PREFIX + "app:$pkg")
        } else if (id.startsWith("link:")) {
            val uuid = id.substringAfter("link:").substringBefore(":")
            if (uuid.isNotEmpty()) keys.add(PREF_KEY_PREFIX + "link:$uuid")
        }
        keys.forEach { key ->
            com.example.core.OverlaySyncManager.syncRemoveQuietly(context, key, PREFS_NAME)
        }
    }

    fun isPackageLaunchable(context: Context, packageName: String): Boolean {
        return try {
            context.packageManager.getLaunchIntentForPackage(packageName) != null
        } catch (e: Exception) {
            false
        }
    }

    @Synchronized
    fun migrateLegacyElements(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(MIGRATION_KEY, false)) {
            return
        }

        try {
            val allPrefs = prefs.all
            val allElementIds = mutableSetOf<String>()

            fun extractIdsFromJsonArray(jsonStr: String?) {
                if (jsonStr.isNullOrEmpty()) return
                try {
                    val arr = JSONArray(jsonStr)
                    for (i in 0 until arr.length()) {
                        val item = arr.optString(i)
                        if (!item.isNullOrEmpty()) {
                            allElementIds.add(item)
                        }
                    }
                } catch (e: Exception) {}
            }

            fun extractIdsFromPlacementJson(jsonStr: String?) {
                if (jsonStr.isNullOrEmpty()) return
                try {
                    val arr = JSONArray(jsonStr)
                    for (i in 0 until arr.length()) {
                        val actionKey = arr.optJSONObject(i)?.optString("actionKey")
                        if (!actionKey.isNullOrEmpty()) allElementIds.add(actionKey)
                    }
                } catch (e: Exception) {}
            }

            fun extractIdsFromHybridJson(jsonStr: String?) {
                if (jsonStr.isNullOrEmpty()) return
                try {
                    val arr = JSONArray(jsonStr)
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i)
                        if (obj != null) {
                            val id = obj.optString("id")
                            if (!id.isNullOrEmpty()) allElementIds.add(id)
                        }
                    }
                } catch (e: Exception) {}
            }

            for ((key, value) in allPrefs) {
                if (value is String) {
                    if (key.startsWith("sidebar_apps") || key.endsWith("_apps") || key.startsWith("hg_") || key.startsWith("wg_")) {
                        extractIdsFromJsonArray(value)
                    } else if (key.startsWith("handle_") && key.contains("_page_") && key.endsWith("_elements")) {
                        extractIdsFromPlacementJson(value)
                    } else if (
                        (key.startsWith("hybrid_grid_") || key.contains("_hybrid_grid_")) &&
                        !key.startsWith("hybrid_grid_cols_") &&
                        !key.startsWith("hybrid_grid_modified_") &&
                        !key.startsWith("hybrid_grid_height_") &&
                        !key.contains("_hybrid_grid_cols_") &&
                        !key.contains("_hybrid_grid_modified_") &&
                        !key.contains("_hybrid_grid_height_")
                    ) {
                        extractIdsFromHybridJson(value)
                    }
                }
            }

            // Also inspect nested folder items, including folders nested inside folders.
            fun collectNestedFolderItems(id: String, depth: Int = 0) {
                if (depth >= 10 || !id.startsWith("folder:")) return
                try {
                    val parts = id.split(":", limit = 3)
                    if (parts.size >= 3) {
                        val obj = JSONObject(parts[2])
                        val itemsArr = obj.optJSONArray("items") ?: return
                        for (j in 0 until itemsArr.length()) {
                            val childId = itemsArr.optString(j)
                            if (childId.isNotBlank() && allElementIds.add(childId)) {
                                collectNestedFolderItems(childId, depth + 1)
                            }
                        }
                    }
                } catch (e: Exception) {
                    LogKeeper.writeLog(TAG, "Error parsing nested folder metadata: ${e.message}")
                }
            }
            allElementIds.toList().forEach { collectNestedFolderItems(it) }

            val pm = context.packageManager
            for (rawId in allElementIds) {
                val id = if (!rawId.contains(":")) "app:$rawId" else rawId
                if (get(context, id) != null) continue

                if (id.startsWith("app:")) {
                    val pkg = id.substringAfter("app:").substringBefore(":")
                    var label = pkg
                    try {
                        val info = pm.getApplicationInfo(pkg, 0)
                        label = pm.getApplicationLabel(info).toString()
                    } catch (e: Exception) {}

                    val iconPath = IconCacheManager.captureAndSavePackageIcon(context, pkg) ?: ""
                    val meta = ElementMetadata(
                        id = id,
                        type = "app",
                        target = pkg,
                        label = label,
                        iconPath = iconPath
                    )
                    save(context, meta)
                } else if (id.startsWith("link:")) {
                    try {
                        val parts = id.split(":", limit = 3)
                        val uuid = if (parts.size >= 2) parts[1] else ""
                        val linkDataStr = if (parts.size >= 3) parts[2] else "{}"
                        val obj = JSONObject(linkDataStr)
                        val url = obj.optString("url", "https://")
                        val label = obj.optString("label", "Link")
                        val iconPath = IconCacheManager.captureAndSaveLinkIcon(context, uuid) ?: ""
                        val meta = ElementMetadata(
                            id = if (uuid.isNotEmpty()) "link:$uuid" else id,
                            type = "link",
                            target = url,
                            label = label,
                            iconPath = iconPath
                        )
                        save(context, meta)
                        if (uuid.isNotEmpty()) {
                            addSavedLinkId(context, uuid)
                        }
                    } catch (e: Exception) {}
                }
            }

            prefs.edit().putBoolean(MIGRATION_KEY, true).apply()
            LogKeeper.writeLog(TAG, "Legacy element metadata migration completed for ${allElementIds.size} elements.")
        } catch (e: Exception) {
            LogKeeper.writeLog(TAG, "Legacy element metadata migration error: ${e.message}")
        }
    }
}
