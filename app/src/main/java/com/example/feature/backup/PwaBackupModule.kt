package com.example.feature.backup

import android.content.Context
import android.content.SharedPreferences
import com.example.core.IconCacheManager
import com.example.data.AppDatabase
import com.example.data.PwaEntity
import com.example.feature.pwa.PwaIconNormalizer
import com.example.feature.pwa.PwaPermissionManager
import com.example.feature.pwa.PwaPermissionPolicy
import com.example.feature.pwa.PwaSiteDataSnapshot
import com.example.feature.pwa.PwaZipImporter
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.util.UUID

/**
 * Full-App-Backup-only PWA module. It retains the original dist ZIP and stores the
 * origin-scoped site-data snapshot separately as a streamed binary archive entry.
 */
object PwaBackupModule {
    const val SCHEMA_VERSION = 1
    const val MAX_PWAS_PER_BACKUP = 16
    const val MAX_PACKAGE_BYTES = 256L * 1024L * 1024L
    const val MAX_SITE_DATA_BYTES = 32L * 1024L * 1024L
    const val MAX_TOTAL_SITE_DATA_BYTES = 128L * 1024L * 1024L
    const val MAX_TOTAL_PACKAGE_BYTES = 256L * 1024L * 1024L
    const val MAX_TOTAL_EXPANDED_BYTES = 256L * 1024L * 1024L
    private const val RESTORE_DISK_RESERVE_BYTES = 32L * 1024L * 1024L

    data class ExportResult(
        val metadata: JSONObject,
        val binaryEntries: Map<String, File>,
        val temporaryFiles: List<File>
    )

    data class RestoreResult(
        val restoredNames: List<String>,
        val warnings: List<String>,
        val details: List<String>
    )

    private data class StagedPwa(
        val id: String,
        val stageDirectory: File,
        val finalDirectory: File,
        val finalEntity: PwaEntity,
        val pendingStage: File,
        val pendingTarget: File,
        val customIconStage: File?,
        val customIconTarget: File,
        val oldEntity: PwaEntity?,
        val backupDirectory: File,
        val oldPendingBackup: File,
        val oldCustomIconBackup: File,
        val oldPreferences: Map<String, *>,
        var directoryMoved: Boolean = false,
        var newDirectoryInstalled: Boolean = false,
        var pendingMoved: Boolean = false,
        var customIconWritten: Boolean = false,
        var databaseWritten: Boolean = false
    )

    fun export(
        context: Context,
        selectedIds: Set<String>,
        siteDataFiles: Map<String, File>
    ): ExportResult {
        require(selectedIds.isNotEmpty()) { "Select at least one installed PWA" }
        require(selectedIds.size <= MAX_PWAS_PER_BACKUP) {
            "A Full App Backup can contain at most $MAX_PWAS_PER_BACKUP selected PWAs"
        }
        require(siteDataFiles.keys == selectedIds) { "Captured PWA data does not match the selected PWA list" }

        val installed = AppDatabase.getDatabase(context).pwaDao().getAllSync().associateBy { it.id }
        require(selectedIds.all { installed.containsKey(it) }) { "One or more selected PWAs are no longer installed" }

        val staging = File(context.filesDir, "pwa_backup_staging").apply { mkdirs() }
        val binary = linkedMapOf<String, File>()
        val temporary = mutableListOf<File>()
        val pwaArray = JSONArray()
        var totalBytes = 0L
        var totalPackageBytes = 0L
        var totalSiteDataBytes = 0L
        var totalExpandedBytes = 0L

        try {
            selectedIds.sorted().forEach { id ->
                PwaSiteDataSnapshot.safeId(id)
                val pwa = installed.getValue(id)
                val packageFile = File(pwa.zipPath)
                require(packageFile.isFile && packageFile.length() in 1..MAX_PACKAGE_BYTES) {
                    "The retained dist ZIP is missing or too large for ${pwa.name}"
                }
                val packageStats = PwaZipImporter.inspectArchive(packageFile)
                totalExpandedBytes += packageStats.totalExpandedBytes
                totalPackageBytes += packageFile.length()
                require(totalExpandedBytes <= MAX_TOTAL_EXPANDED_BYTES &&
                    totalPackageBytes <= MAX_TOTAL_PACKAGE_BYTES) {
                    "Selected PWA packages exceed the safe combined package/extraction budget"
                }
                val siteDataFile = siteDataFiles[id]
                    ?: error("No site-data snapshot was captured for ${pwa.name}")
                val canonicalStage = staging.canonicalFile.path + File.separator
                require(siteDataFile.isFile &&
                    siteDataFile.canonicalPath.startsWith(canonicalStage) &&
                    siteDataFile.length() in 1..MAX_SITE_DATA_BYTES) {
                    "The site-data snapshot for ${pwa.name} is missing or outside the backup staging area"
                }
                validateSiteDataSnapshot(siteDataFile, pwa.id)

                val packagePath = "pwas/$id/package.zip"
                val dataPath = "pwas/$id/site-data.json"
                binary[packagePath] = packageFile
                binary[dataPath] = siteDataFile
                totalBytes += packageFile.length() + siteDataFile.length()
                totalSiteDataBytes += siteDataFile.length()
                require(totalSiteDataBytes <= MAX_TOTAL_SITE_DATA_BYTES) {
                    "Selected PWA site data exceeds the combined 128 MiB backup limit"
                }

                val customSource = IconCacheManager.getCustomIconFile(context, "pwa_$id")
                val customPath = "pwas/$id/custom_icon.webp"
                val normalizedCustom = if (customSource.isFile && customSource.length() > 0L) {
                    val target = File(staging, "$id.custom-normalized.webp")
                    require(PwaIconNormalizer.normalize(customSource, target)) {
                        "Custom icon for ${pwa.name} could not be safely normalized"
                    }
                    temporary.add(target)
                    binary[customPath] = target
                    totalBytes += target.length()
                    target
                } else null

                val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
                val policy = PwaPermissionManager.getPolicy(context, id)
                val item = JSONObject()
                    .put("id", pwa.id)
                    .put("name", pwa.name)
                    .put("shortName", pwa.shortName)
                    .put("description", pwa.description)
                    .put("startUrl", pwa.startUrl)
                    .put("scope", pwa.scope)
                    .put("displayMode", pwa.displayMode)
                    .put("orientation", pwa.orientation)
                    .put("themeColor", pwa.themeColor)
                    .put("backgroundColor", pwa.backgroundColor)
                    .put("packageSize", packageFile.length())
                    .put("version", pwa.version)
                    .put("createdAt", pwa.createdAt)
                    .put("updatedAt", pwa.updatedAt)
                    .put("lastLaunchedAt", pwa.lastLaunchedAt)
                    .put("orientationPreference", prefs.getString("pwa_pref_${id}_orientation", "manifest") ?: "manifest")
                    .put("closeButtonPreference", prefs.getString("pwa_pref_${id}_close_button", "show") ?: "show")
                    .put("permissionInternet", policy.internetAllowed)
                    .put("permissionFiles", policy.filesAllowed)
                    .put("permissionCamera", policy.cameraAllowed)
                    .put("permissionMicrophone", policy.microphoneAllowed)
                    .put("permissionLocation", policy.locationAllowed)
                    .put("permissionSound", policy.soundAllowed)
                    .put("hasCustomIcon", normalizedCustom != null)
                    .put("packagePath", packagePath)
                    .put("siteDataPath", dataPath)
                if (normalizedCustom != null) item.put("customIconPath", customPath)
                pwaArray.put(item)
            }

            require(totalBytes <= 768L * 1024L * 1024L) { "Selected PWA data exceeds the Full App Backup size limit" }
            val metadata = JSONObject()
                .put("schemaVersion", SCHEMA_VERSION)
                .put("pwas", pwaArray)
            validateMetadata(metadata)
            return ExportResult(metadata, binary, temporary + siteDataFiles.values)
        } catch (failure: Throwable) {
            temporary.forEach { it.delete() }
            siteDataFiles.values.forEach { it.delete() }
            throw failure
        }
    }

    fun validateMetadata(payload: JSONObject) {
        require(payload.optInt("schemaVersion", -1) == SCHEMA_VERSION) { "Unsupported PWA backup schema" }
        val pwas = payload.optJSONArray("pwas") ?: error("PWA backup list is missing")
        require(pwas.length() in 1..MAX_PWAS_PER_BACKUP) { "Invalid PWA backup count" }
        val ids = HashSet<String>()
        for (index in 0 until pwas.length()) {
            val item = pwas.optJSONObject(index) ?: error("Invalid PWA backup item")
            val id = item.optString("id")
            PwaSiteDataSnapshot.safeId(id)
            require(ids.add(id)) { "Duplicate PWA identifier in backup" }
            require(item.optString("name").isNotBlank()) { "PWA name is missing" }
            require(item.optString("startUrl").isNotBlank()) { "PWA start URL is missing" }
            require(item.optString("scope").isNotBlank()) { "PWA scope is missing" }
            require(item.optString("packagePath") == "pwas/$id/package.zip") { "Invalid PWA package path" }
            require(item.optString("siteDataPath") == "pwas/$id/site-data.json") { "Invalid PWA site-data path" }
            if (item.optBoolean("hasCustomIcon", false)) {
                require(item.optString("customIconPath") == "pwas/$id/custom_icon.webp") {
                    "Invalid PWA custom-icon path"
                }
            } else {
                require(!item.has("customIconPath")) { "Unexpected custom-icon path" }
            }
        }
    }

    fun validateBinaryEntries(payload: JSONObject, binaryEntries: Map<String, File>) {
        validateMetadata(payload)
        val expected = linkedSetOf<String>()
        var totalPackageBytes = 0L
        var totalSiteDataBytes = 0L
        var totalExpandedBytes = 0L
        val pwas = payload.getJSONArray("pwas")
        for (index in 0 until pwas.length()) {
            val item = pwas.getJSONObject(index)
            expected.add(item.getString("packagePath"))
            expected.add(item.getString("siteDataPath"))
            if (item.optBoolean("hasCustomIcon", false)) expected.add(item.getString("customIconPath"))
        }
        require(binaryEntries.keys == expected) { "PWA backup binary files do not match the PWA manifest" }
        expected.forEach { path ->
            val file = binaryEntries[path] ?: error("PWA backup file is missing: $path")
            when {
                path.endsWith("/package.zip") -> {
                    require(file.isFile && file.length() in 1..MAX_PACKAGE_BYTES) { "PWA dist ZIP is missing or oversized" }
                    totalPackageBytes += file.length()
                    totalExpandedBytes += PwaZipImporter.inspectArchive(file).totalExpandedBytes
                }
                path.endsWith("/site-data.json") -> {
                    require(file.isFile && file.length() in 1..MAX_SITE_DATA_BYTES) { "PWA site-data file is missing or oversized" }
                    totalSiteDataBytes += file.length()
                    validateSiteDataSnapshot(file, path.substringAfter("pwas/").substringBefore("/"))
                }
                path.endsWith("/custom_icon.webp") ->
                    require(file.isFile && file.length() in 1..PwaIconNormalizer.MAX_OUTPUT_BYTES) { "PWA custom icon is invalid or oversized" }
            }
        }
        require(totalPackageBytes <= MAX_TOTAL_PACKAGE_BYTES) { "PWA dist ZIPs exceed the combined 256 MiB limit" }
        require(totalSiteDataBytes <= MAX_TOTAL_SITE_DATA_BYTES) { "PWA site data exceeds the combined 128 MiB limit" }
        require(totalExpandedBytes <= MAX_TOTAL_EXPANDED_BYTES) { "PWA packages exceed the combined 256 MiB extraction limit" }
    }

    fun restore(
        context: Context,
        payload: JSONObject,
        binaryEntries: Map<String, File>,
        selectedIds: Set<String>
    ): RestoreResult {
        validateBinaryEntries(payload, binaryEntries)
        require(selectedIds.isNotEmpty()) { "Select at least one PWA to restore" }
        val metadataById = linkedMapOf<String, JSONObject>()
        val pwas = payload.getJSONArray("pwas")
        for (index in 0 until pwas.length()) {
            val item = pwas.getJSONObject(index)
            metadataById[item.getString("id")] = item
        }
        require(selectedIds.all { metadataById.containsKey(it) }) { "A selected PWA is not present in this backup" }

        // Preflight the selected packages before extracting or replacing anything. This
        // keeps aggregate disk use bounded on low-memory / low-storage devices.
        val packageStats = linkedMapOf<String, PwaZipImporter.PackageArchiveStats>()
        var selectedPackageBytes = 0L
        var selectedSiteDataBytes = 0L
        var selectedExpandedBytes = 0L
        var selectedIconBytes = 0L
        selectedIds.forEach { id ->
            val item = metadataById.getValue(id)
            val packageFile = binaryEntries.getValue(item.getString("packagePath"))
            val siteDataFile = binaryEntries.getValue(item.getString("siteDataPath"))
            val stats = PwaZipImporter.inspectArchive(packageFile)
            packageStats[id] = stats
            selectedPackageBytes += packageFile.length()
            selectedSiteDataBytes += siteDataFile.length()
            selectedExpandedBytes += stats.totalExpandedBytes
            if (item.optBoolean("hasCustomIcon", false)) {
                selectedIconBytes += binaryEntries.getValue(item.getString("customIconPath")).length()
            }
        }
        require(selectedPackageBytes <= MAX_TOTAL_PACKAGE_BYTES) { "Selected PWA packages exceed the 256 MiB combined limit" }
        require(selectedSiteDataBytes <= MAX_TOTAL_SITE_DATA_BYTES) { "Selected PWA site data exceeds the 128 MiB combined limit" }
        require(selectedExpandedBytes <= MAX_TOTAL_EXPANDED_BYTES) { "Selected PWA packages expand beyond the 256 MiB combined limit" }
        val requiredStorage = selectedPackageBytes + selectedSiteDataBytes + selectedExpandedBytes +
            selectedIconBytes + RESTORE_DISK_RESERVE_BYTES
        require(context.filesDir.usableSpace >= requiredStorage) {
            "Not enough free device storage for a safe PWA restore. Free space and try again."
        }

        val stagingRoot = File(context.filesDir, "pwa_restore_staging/${UUID.randomUUID()}").apply { mkdirs() }
        val dao = AppDatabase.getDatabase(context).pwaDao()
        val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
        val staged = mutableListOf<StagedPwa>()
        val committed = mutableListOf<StagedPwa>()
        var preparingStageDirectory: File? = null
        require(stagingRoot.mkdirs() || stagingRoot.isDirectory) { "Unable to create PWA restore staging directory" }

        try {
            // Prepare every selected package and icon before replacing any installed PWA.
            selectedIds.sorted().forEach { id ->
                val item = metadataById.getValue(id)
                val stagingId = "restore_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                preparingStageDirectory = File(context.filesDir, "pwa/$stagingId")
                val packageFile = binaryEntries.getValue(item.getString("packagePath"))
                val stagedEntity = packageFile.inputStream().use { input ->
                    PwaZipImporter.unpackAndBuildEntity(
                        context = context,
                        inputStream = input,
                        originalFileName = item.optString("name", "Offline PWA") + ".zip",
                        targetPwaId = stagingId,
                        persistElementMetadata = false,
                        maxTotalExpandedBytes = packageStats.getValue(id).totalExpandedBytes
                    )
                }
                val stageDirectory = preparingStageDirectory!!
                require(stageDirectory.isDirectory) { "PWA package staging failed for ${item.optString("name")}" }

                val stageCanonical = stageDirectory.canonicalFile
                val unpackedCanonical = File(stagedEntity.unpackedPath).canonicalFile
                require(unpackedCanonical.path.startsWith(stageCanonical.path + File.separator) ||
                    unpackedCanonical == stageCanonical) {
                    "PWA package extraction path escaped its staging directory"
                }
                val relativeUnpacked = unpackedCanonical.relativeTo(stageCanonical)
                val finalDirectory = File(context.filesDir, "pwa/$id")
                val finalUnpacked = File(finalDirectory, relativeUnpacked.path)

                val packageStart = item.getString("startUrl").removePrefix("./").removePrefix("/")
                require(File(unpackedCanonical, packageStart).exists() || File(unpackedCanonical, "index.html").exists()) {
                    "PWA start page is missing from its retained dist ZIP: ${item.optString("name")}"
                }

                val customIconStage = if (item.optBoolean("hasCustomIcon", false)) {
                    File(stagingRoot, "$id.custom_icon.webp").also { target ->
                        val source = binaryEntries.getValue(item.getString("customIconPath"))
                        require(PwaIconNormalizer.normalize(source, target)) {
                            "Custom icon for ${item.optString("name")} could not be decoded safely"
                        }
                    }
                } else null

                val siteDataStage = File(stagingRoot, "$id.site-data.json").also { target ->
                    binaryEntries.getValue(item.getString("siteDataPath")).copyTo(target, overwrite = true)
                    val snapshot = JSONObject(target.readText(Charsets.UTF_8))
                    require(snapshot.optInt("schemaVersion", -1) == 1) { "Unsupported site-data snapshot for ${item.optString("name")}" }
                    require(snapshot.optString("origin") == "https://pwa-$id.local") {
                        "Site-data origin does not match the original PWA ID for ${item.optString("name")}"
                    }
                }

                val customTarget = IconCacheManager.getCustomIconFile(context, "pwa_$id")
                val pendingTarget = PwaSiteDataSnapshot.pendingFile(context, id)
                val oldEntity = dao.getById(id)
                val oldPreferences = prefs.all.filterKeys {
                    it.startsWith("pwa_pref_${id}_") || it.startsWith("pwa_perm_${id}_")
                }
                val finalIcon = customIconStage?.let { customTarget.absolutePath }
                    ?: if (File(stageDirectory, "app_icon.webp").isFile) {
                        File(finalDirectory, "app_icon.webp").absolutePath
                    } else null

                val finalEntity = stagedEntity.copy(
                    id = id,
                    name = item.optString("name"),
                    shortName = item.optString("shortName"),
                    description = item.optString("description"),
                    startUrl = item.optString("startUrl"),
                    scope = item.optString("scope", "/"),
                    displayMode = item.optString("displayMode", "standalone"),
                    orientation = item.optString("orientation", "any"),
                    themeColor = item.optString("themeColor", "#1E1E2E"),
                    backgroundColor = item.optString("backgroundColor", "#121212"),
                    iconPath = finalIcon,
                    zipPath = File(finalDirectory, "package.zip").absolutePath,
                    unpackedPath = finalUnpacked.absolutePath,
                    packageSize = packageFile.length(),
                    version = item.optString("version", "1.0.0"),
                    createdAt = item.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = item.optLong("updatedAt", System.currentTimeMillis()),
                    lastLaunchedAt = item.optLong("lastLaunchedAt", 0L)
                )

                staged.add(
                    StagedPwa(
                        id = id,
                        stageDirectory = stageDirectory,
                        finalDirectory = finalDirectory,
                        finalEntity = finalEntity,
                        pendingStage = siteDataStage,
                        pendingTarget = pendingTarget,
                        customIconStage = customIconStage,
                        customIconTarget = customTarget,
                        oldEntity = oldEntity,
                        backupDirectory = File(stagingRoot, "$id.previous"),
                        oldPendingBackup = File(stagingRoot, "$id.previous-pending"),
                        oldCustomIconBackup = File(stagingRoot, "$id.previous-icon"),
                        oldPreferences = oldPreferences
                    )
                )
                preparingStageDirectory = null
            }

            // Commit each staged PWA. Any failure restores all previously committed PWA records.
            staged.forEach { item ->
                committed.add(item)
                if (item.finalDirectory.exists()) {
                    require(item.finalDirectory.renameTo(item.backupDirectory)) {
                        "Unable to stage the previous PWA directory for ${item.finalEntity.name}"
                    }
                    item.directoryMoved = true
                }
                if (item.pendingTarget.isFile) {
                    item.pendingTarget.parentFile?.mkdirs()
                    item.pendingTarget.copyTo(item.oldPendingBackup, overwrite = true)
                }
                if (item.customIconTarget.isFile) {
                    item.customIconTarget.copyTo(item.oldCustomIconBackup, overwrite = true)
                }
                require(item.stageDirectory.renameTo(item.finalDirectory)) {
                    "Unable to install the restored PWA package for ${item.finalEntity.name}"
                }
                item.newDirectoryInstalled = true
                item.pendingTarget.parentFile?.mkdirs()
                item.pendingMoved = true
                require(item.pendingStage.renameTo(item.pendingTarget) || run {
                    item.pendingStage.copyTo(item.pendingTarget, overwrite = true)
                    item.pendingStage.delete()
                    item.pendingTarget.isFile
                }) { "Unable to queue restored site data for ${item.finalEntity.name}" }

                IconCacheManager.evictPwaIcon(item.id)
                if (item.customIconStage != null) {
                    item.customIconWritten = true
                    IconCacheManager.removeCustomIcon(context, "pwa_${item.id}")
                    item.customIconStage.copyTo(item.customIconTarget, overwrite = true)
                    item.customIconWritten = true
                } else {
                    item.customIconWritten = true
                    IconCacheManager.removeCustomIcon(context, "pwa_${item.id}")
                }

                dao.insert(item.finalEntity)
                item.databaseWritten = true

                val meta = metadataById.getValue(item.id)
                check(prefs.edit()
                    .putString("pwa_pref_${item.id}_orientation", meta.optString("orientationPreference", "manifest"))
                    .putString("pwa_pref_${item.id}_close_button", meta.optString("closeButtonPreference", "show"))
                    .commit()) { "PWA preferences could not be restored for ${item.finalEntity.name}" }

                PwaPermissionManager.savePolicy(
                    context,
                    item.id,
                    PwaPermissionPolicy(
                        internetAllowed = meta.optBoolean("permissionInternet", false),
                        filesAllowed = meta.optBoolean("permissionFiles", false),
                        cameraAllowed = meta.optBoolean("permissionCamera", false),
                        microphoneAllowed = meta.optBoolean("permissionMicrophone", false),
                        locationAllowed = meta.optBoolean("permissionLocation", false),
                        soundAllowed = meta.optBoolean("permissionSound", false)
                    )
                )
                com.example.feature.sidebar.ElementMetadataStore.savePwaElement(
                    context,
                    item.id,
                    item.finalEntity.name,
                    item.finalEntity.iconPath
                )
                item.finalEntity.iconPath?.let { IconCacheManager.getPwaIcon(context, item.id, it) }
            }

            staged.forEach { item ->
                item.backupDirectory.deleteRecursively()
                item.oldPendingBackup.delete()
                item.oldCustomIconBackup.delete()
            }
            staged.forEach { it.stageDirectory.deleteRecursively() }
            stagingRoot.deleteRecursively()
            return RestoreResult(
                restoredNames = staged.map { it.finalEntity.name },
                warnings = listOf(
                    "PWA cookies and active login sessions are not transferred; some PWAs may ask you to sign in again.",
                    "Android SAF file grants are device-specific and must be granted again on the destination device."
                ),
                details = listOf(
                    "Original PWA dist ZIPs and normalized custom icons were restored.",
                    "Persistent localStorage, IndexedDB and Cache Storage snapshots are queued and will be applied before each PWA's next normal launch."
                )
            )
        } catch (failure: Throwable) {
            val rollbackErrors = mutableListOf<String>()
            preparingStageDirectory?.deleteRecursively()
            committed.asReversed().forEach { item ->
                try {
                    if (item.databaseWritten) {
                        if (item.oldEntity != null) dao.insert(item.oldEntity) else dao.deleteById(item.id)
                    }
                    if (item.pendingMoved) item.pendingTarget.delete()
                    if (item.oldPendingBackup.isFile) item.oldPendingBackup.copyTo(item.pendingTarget, overwrite = true)
                    if (item.customIconWritten) {
                        IconCacheManager.evictPwaIcon(item.id)
                        IconCacheManager.removeCustomIcon(context, "pwa_${item.id}")
                        if (item.oldCustomIconBackup.isFile) item.oldCustomIconBackup.copyTo(item.customIconTarget, overwrite = true)
                    }
                    if (item.newDirectoryInstalled && item.finalDirectory.exists()) item.finalDirectory.deleteRecursively()
                    if (item.directoryMoved && item.backupDirectory.exists()) {
                        check(item.backupDirectory.renameTo(item.finalDirectory)) { "Unable to restore previous PWA files" }
                    }
                    restorePreferences(prefs, item.id, item.oldPreferences)
                    PwaPermissionManager.savePolicy(context, item.id, policyFromPreferences(item.id, item.oldPreferences))
                    IconCacheManager.evictPwaIcon(item.id)
                    if (item.oldEntity != null) {
                        com.example.feature.sidebar.ElementMetadataStore.savePwaElement(
                            context, item.id, item.oldEntity.name, item.oldEntity.iconPath
                        )
                        IconCacheManager.getPwaIcon(context, item.id, item.oldEntity.iconPath)
                    } else {
                        com.example.feature.sidebar.ElementMetadataStore.remove(context, "pwa:${item.id}")
                    }
                } catch (rollbackFailure: Throwable) {
                    rollbackErrors.add("${item.id}: ${rollbackFailure.message ?: rollbackFailure.javaClass.simpleName}")
                }
            }
            staged.forEach { it.stageDirectory.deleteRecursively() }
            if (rollbackErrors.isEmpty()) stagingRoot.deleteRecursively()
            val message = buildString {
                append("PWA restore failed: ")
                append(failure.message ?: failure.javaClass.simpleName)
                if (rollbackErrors.isNotEmpty()) {
                    append(". PWA rollback was incomplete: ").append(rollbackErrors.joinToString("; "))
                    append(". Recovery files were retained at ").append(stagingRoot.absolutePath)
                }
            }
            throw IllegalStateException(message, failure)
        }
    }

    fun pwaSummaries(payload: JSONObject): List<Pair<String, String>> {
        validateMetadata(payload)
        val pwas = payload.getJSONArray("pwas")
        return (0 until pwas.length()).map { index ->
            val item = pwas.getJSONObject(index)
            item.getString("id") to item.optString("name", "Offline PWA")
        }
    }

    private fun validateSiteDataSnapshot(file: File, id: String) {
        val prefix = ByteArray(512)
        val count = FileInputStream(file).use { it.read(prefix) }
        require(count > 0) { "PWA site-data snapshot is empty" }
        val header = String(prefix, 0, count, Charsets.UTF_8)
        val expected = """{"schemaVersion":1,"origin":"https://pwa-$id.local","""
        require(header.startsWith(expected)) {
            "PWA site-data snapshot schema or origin does not match its package identifier"
        }
    }

    private fun restorePreferences(prefs: SharedPreferences, id: String, old: Map<String, *>) {
        val prefixA = "pwa_pref_${id}_"
        val prefixB = "pwa_perm_${id}_"
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(prefixA) || it.startsWith(prefixB) }.forEach(editor::remove)
        old.forEach { (key, value) ->
            when (value) {
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        check(editor.commit()) { "Unable to restore previous PWA preferences" }
    }

    private fun policyFromPreferences(id: String, values: Map<String, *>): PwaPermissionPolicy =
        PwaPermissionPolicy(
            internetAllowed = values["pwa_perm_${id}_internet"] as? Boolean ?: false,
            filesAllowed = values["pwa_perm_${id}_files"] as? Boolean ?: false,
            cameraAllowed = values["pwa_perm_${id}_camera"] as? Boolean ?: false,
            microphoneAllowed = values["pwa_perm_${id}_microphone"] as? Boolean ?: false,
            locationAllowed = values["pwa_perm_${id}_location"] as? Boolean ?: false,
            soundAllowed = values["pwa_perm_${id}_sound"] as? Boolean ?: false
        )
}
