package com.example.feature.pwa

import android.content.Context
import android.net.Uri
import com.example.core.LogKeeper
import com.example.data.AppDatabase
import com.example.data.PwaEntity
import com.example.feature.sidebar.ElementMetadataStore
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * PwaZipImporter: Handles persistent import of Offline PWA dist.zip packages.
 *
 * Requirements enforced:
 * 1. The original dist.zip is permanently retained on disk (not discarded).
 * 2. Assets are safely unpacked into an isolated directory.
 * 3. Manifest metadata (name, icons, start_url, colors) is extracted automatically.
 * 4. PwaEntity record is stored in Room database.
 */
object PwaZipImporter {

    private const val MAX_PACKAGE_BYTES = 256L * 1024L * 1024L
    private const val MAX_ZIP_ENTRY_BYTES = 64L * 1024L * 1024L
    private const val MAX_TOTAL_EXPANDED_BYTES = 512L * 1024L * 1024L
    private const val MAX_ZIP_ENTRIES = 5000
    private const val MAX_COMPRESSION_RATIO = 2000L
    private const val COMPRESSION_RATIO_SLACK_BYTES = 1024L * 1024L

    fun importZipUri(context: Context, zipUri: Uri, originalFileName: String?): PwaEntity {
        val resolver = context.contentResolver
        val inputStream = resolver.openInputStream(zipUri)
            ?: throw IllegalStateException("Unable to open input stream for URI: $zipUri")
        val fileName = originalFileName ?: "pwa_bundle.zip"
        return inputStream.use { stream ->
            importZipStream(context, stream, fileName)
        }
    }

    fun unpackAndBuildEntity(
        context: Context,
        inputStream: InputStream,
        originalFileName: String,
        targetPwaId: String? = null,
        persistElementMetadata: Boolean = true,
        maxTotalExpandedBytes: Long = MAX_TOTAL_EXPANDED_BYTES
    ): PwaEntity {
        val startTime = System.currentTimeMillis()
        LogKeeper.log(context, "PWA", "PWA import started for file: $originalFileName")

        val pwaId = targetPwaId ?: ("pwa_" + UUID.randomUUID().toString().replace("-", "").take(16))
        require(pwaId.matches(Regex("^[A-Za-z0-9_-]{1,64}$"))) { "Invalid PWA identifier" }
        val pwaDir = File(context.filesDir, "pwa/$pwaId")
        if (!pwaDir.exists()) pwaDir.mkdirs()

        // 1. Permanently retain original source dist.zip
        val retainedZipFile = File(pwaDir, "package.zip")
        val packageSize: Long
        val rawUnpackDir = File(pwaDir, "unpacked")
        try {
            packageSize = copyStreamToFile(inputStream, retainedZipFile)
            val archiveStats = inspectArchive(retainedZipFile)
            require(archiveStats.totalExpandedBytes <= maxTotalExpandedBytes) {
                "Selected PWA packages exceed the remaining safe extraction budget"
            }
            require(rawUnpackDir.mkdirs() || rawUnpackDir.isDirectory) { "Unable to create PWA extraction directory" }
            unzip(retainedZipFile, rawUnpackDir, maxTotalExpandedBytes)
        } catch (e: Exception) {
            pwaDir.deleteRecursively()
            LogKeeper.logError(context, "PWA", "ZIP unpack failed for $originalFileName", e)
            throw e
        }

        // Check if this is a portable PWA backup archive (.zip containing pwa_metadata.json + package.zip)
        val backupMetaFile = File(rawUnpackDir, "pwa_metadata.json")
        val innerPackageZip = File(rawUnpackDir, "package.zip")
        var backupCustomIconFile: File? = null

        if (backupMetaFile.exists() && innerPackageZip.exists()) {
            LogKeeper.log(context, "PWA", "Detected portable PWA backup archive. Unpacking inner package...")
            try {
                val backupIcon = File(rawUnpackDir, "custom_icon.webp")
                if (backupIcon.exists() && backupIcon.length() > 0) {
                    val destCustomIcon = com.example.core.IconCacheManager.getCustomIconFile(context, "pwa_$pwaId")
                    check(PwaIconNormalizer.normalize(backupIcon, destCustomIcon)) {
                        "Custom PWA icon is invalid or exceeds safe image bounds"
                    }
                    backupCustomIconFile = destCustomIcon
                }

                // Restore user preferences
                val metaJson = org.json.JSONObject(backupMetaFile.readText(Charsets.UTF_8))
                val orientationPref = metaJson.optString("orientationPreference", "manifest")
                val closeButtonPref = metaJson.optString("closeButtonPreference", "show")
                val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
                prefs.edit()
                    .putString("pwa_pref_${pwaId}_orientation", orientationPref)
                    .putString("pwa_pref_${pwaId}_close_button", closeButtonPref)
                    .commit()
                com.example.core.OverlaySyncManager.syncString(context, "pwa_pref_${pwaId}_orientation", orientationPref)
                com.example.core.OverlaySyncManager.syncString(context, "pwa_pref_${pwaId}_close_button", closeButtonPref)

                // Restore capability permission policy
                val restoredPolicy = PwaPermissionPolicy(
                    internetAllowed = metaJson.optBoolean("permissionInternet", false),
                    filesAllowed = metaJson.optBoolean("permissionFiles", false),
                    cameraAllowed = metaJson.optBoolean("permissionCamera", false),
                    microphoneAllowed = metaJson.optBoolean("permissionMicrophone", false),
                    locationAllowed = metaJson.optBoolean("permissionLocation", false),
                    soundAllowed = metaJson.optBoolean("permissionSound", false)
                )
                PwaPermissionManager.savePolicy(context, pwaId, restoredPolicy)

                // Replace retained package with the inner original package
                val tempZip = File(pwaDir, "temp_package.zip")
                innerPackageZip.copyTo(tempZip, overwrite = true)
                rawUnpackDir.deleteRecursively()
                rawUnpackDir.mkdirs()
                unzip(tempZip, rawUnpackDir, MAX_TOTAL_EXPANDED_BYTES)
                tempZip.copyTo(retainedZipFile, overwrite = true)
                tempZip.delete()
            } catch (e: Exception) {
                LogKeeper.logError(context, "PWA", "Error parsing backup archive bundle: ${e.message}", e)
                throw IllegalArgumentException("Invalid portable PWA package backup", e)
            }
        }

        // 3. Locate web root (directory containing index.html or manifest.json)
        val effectiveWebRoot = locateWebRoot(rawUnpackDir)

        // 4. Locate and parse manifest
        val manifestFile = locateManifest(effectiveWebRoot)
        val baseFallbackName = originalFileName
            .substringBeforeLast(".zip")
            .substringBeforeLast(".dist")
            .replace("_", " ")
            .replace("-", " ")
            .trim()
            .ifBlank { "Offline PWA" }

        val manifestData = if (manifestFile != null) {
            PwaManifestParser.parse(manifestFile, baseFallbackName)
        } else {
            PwaManifestData(name = baseFallbackName)
        }

        // 5. Locate and extract application icon
        val resolvedDefaultIcon = resolveAndCopyIcon(effectiveWebRoot, pwaDir, manifestData.iconRelativePath)
        val iconFile = backupCustomIconFile ?: resolvedDefaultIcon

        // 6. Verify startUrl exists or fallback to index.html
        val resolvedStartUrl = verifyStartUrl(effectiveWebRoot, manifestData.startUrl)

        // Cache metadata into ElementMetadataStore for fast zero-database grid resolution
        if (persistElementMetadata) {
            ElementMetadataStore.savePwaElement(context, pwaId, manifestData.name, iconFile?.absolutePath)
        }

        val duration = System.currentTimeMillis() - startTime
        LogKeeper.log(context, "PWA", "PWA import finished: pwaId=$pwaId, name='${manifestData.name}', size=${packageSize}B, duration=${duration}ms")

        // 7. Create PwaEntity
        return PwaEntity(
            id = pwaId,
            name = manifestData.name,
            shortName = manifestData.shortName,
            description = manifestData.description,
            startUrl = resolvedStartUrl,
            scope = manifestData.scope,
            displayMode = manifestData.displayMode,
            orientation = manifestData.orientation,
            themeColor = manifestData.themeColor,
            backgroundColor = manifestData.backgroundColor,
            iconPath = iconFile?.absolutePath,
            zipPath = retainedZipFile.absolutePath,
            unpackedPath = effectiveWebRoot.absolutePath,
            packageSize = packageSize,
            version = "1.0.0",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastLaunchedAt = 0L
        )
    }

    fun importZipStream(context: Context, inputStream: InputStream, originalFileName: String): PwaEntity {
        val entity = unpackAndBuildEntity(context, inputStream, originalFileName)
        try {
            AppDatabase.getDatabase(context).pwaDao().insert(entity)
        } catch (failure: Throwable) {
            PwaStorageManager.deletePwaFiles(context, entity.id)
            com.example.core.IconCacheManager.removeCustomIcon(context, "pwa_${entity.id}")
            throw IllegalStateException("PWA database record could not be saved", failure)
        }
        com.example.feature.sidebar.ElementMetadataStore.savePwaElement(
            context,
            entity.id,
            entity.name,
            entity.iconPath
        )
        if (!entity.iconPath.isNullOrEmpty()) {
            com.example.core.IconCacheManager.getPwaIcon(context, entity.id, entity.iconPath)
        }
        return entity
    }

    private fun copyStreamToFile(input: InputStream, output: File): Long {
        var totalBytes = 0L
        try {
            FileOutputStream(output).use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    totalBytes += read
                    require(totalBytes <= MAX_PACKAGE_BYTES) { "PWA dist ZIP exceeds the 256 MiB package limit" }
                    out.write(buffer, 0, read)
                }
                out.flush()
                out.fd.sync()
            }
            return totalBytes
        } catch (failure: Throwable) {
            output.delete()
            throw failure
        }
    }

    data class PackageArchiveStats(
        val entryCount: Int,
        val totalExpandedBytes: Long,
        val largestEntryBytes: Long
    )

    /**
     * Reads only the ZIP central directory. This lets Full App Restore preflight aggregate
     * extraction size and free-space requirements before creating any PWA directories.
     */
    fun inspectArchive(zipFile: File): PackageArchiveStats {
        require(zipFile.isFile && zipFile.length() in 1..MAX_PACKAGE_BYTES) {
            "PWA dist ZIP is missing or exceeds the 256 MiB limit"
        }
        val seen = HashSet<String>()
        var count = 0
        var fileCount = 0
        var total = 0L
        var largest = 0L
        ZipFile(zipFile).use { archive ->
            val entries = archive.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                count++
                require(count <= MAX_ZIP_ENTRIES) { "PWA package contains too many ZIP entries" }
                require(isSafeZipEntryName(entry.name)) { "PWA package contains an unsafe ZIP path" }
                require(seen.add(entry.name)) { "PWA package contains a duplicate ZIP path: \${entry.name}" }
                if (entry.isDirectory) continue
                fileCount++
                require(entry.size >= 0L && entry.size <= MAX_ZIP_ENTRY_BYTES) {
                    "PWA asset has an unknown or excessive uncompressed size"
                }
                require(entry.compressedSize >= 0L) { "PWA asset has an invalid compressed size" }
                if (entry.compressedSize == 0L) {
                    require(entry.size == 0L) { "PWA asset has an invalid compression size" }
                } else {
                    require(entry.size <= entry.compressedSize * MAX_COMPRESSION_RATIO + COMPRESSION_RATIO_SLACK_BYTES) {
                        "PWA package contains an excessive compression ratio"
                    }
                }
                total += entry.size
                require(total <= MAX_TOTAL_EXPANDED_BYTES) {
                    "PWA package expands beyond the 512 MiB safety limit"
                }
                largest = maxOf(largest, entry.size)
            }
        }
        require(count > 0 && fileCount > 0) { "PWA distribution ZIP contains no files" }
        return PackageArchiveStats(count, total, largest)
    }

    private fun unzip(zipFile: File, destinationDir: File, maxTotalExpandedBytes: Long) {
        val root = destinationDir.canonicalFile
        val rootPrefix = root.path + File.separator
        val seen = HashSet<String>()
        var totalExpanded = 0L
        var entryCount = 0
        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                require(entryCount <= MAX_ZIP_ENTRIES) { "PWA package contains too many ZIP entries" }
                require(isSafeZipEntryName(entry.name)) { "PWA package contains an unsafe ZIP path" }
                require(seen.add(entry.name)) { "PWA package contains a duplicate ZIP path: ${entry.name}" }
                val outputFile = File(root, entry.name).canonicalFile
                require(outputFile.path.startsWith(rootPrefix)) {
                    "ZIP entry is outside of destination directory: ${entry.name}"
                }
                if (entry.isDirectory) {
                    require(outputFile.mkdirs() || outputFile.isDirectory) { "Unable to create PWA asset directory" }
                } else {
                    if (entry.size >= 0L) require(entry.size <= MAX_ZIP_ENTRY_BYTES) {
                        "PWA asset exceeds the per-file extraction limit"
                    }
                    outputFile.parentFile?.mkdirs()
                    var entryBytes = 0L
                    FileOutputStream(outputFile).use { fos ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = zis.read(buffer)
                            if (count < 0) break
                            entryBytes += count
                            totalExpanded += count
                            require(entryBytes <= MAX_ZIP_ENTRY_BYTES) { "PWA asset exceeds the per-file extraction limit" }
                            require(totalExpanded <= maxTotalExpandedBytes) {
                                "PWA package expands beyond the 512 MiB safety limit"
                            }
                            fos.write(buffer, 0, count)
                        }
                        fos.flush()
                    }
                }
                zis.closeEntry()
                if (entry.compressedSize > 0L && !entry.isDirectory) {
                    require((if (entry.isDirectory) 0L else outputFile.length()) <=
                        entry.compressedSize * MAX_COMPRESSION_RATIO + COMPRESSION_RATIO_SLACK_BYTES) {
                        "PWA package contains an excessive compression ratio"
                    }
                }
            }
        }
        require(entryCount > 0) { "PWA distribution ZIP is empty" }
    }

    private fun isSafeZipEntryName(name: String): Boolean {
        if (name.isBlank() || name.startsWith("/") || name.startsWith("\\") || name.contains('\\')) return false
        if (name.contains(':')) return false
        val normalized = name.removeSuffix("/")
        return normalized.isNotBlank() && normalized.split('/').none { it.isBlank() || it == "." || it == ".." }
    }

    private fun locateWebRoot(unpackedDir: File): File {
        // If index.html is directly in unpackedDir, it's the root
        if (File(unpackedDir, "index.html").exists()) return unpackedDir

        // Check if there is a single subdirectory containing index.html (e.g. dist/index.html)
        val subDirs = unpackedDir.listFiles { f -> f.isDirectory } ?: return unpackedDir
        for (sub in subDirs) {
            if (File(sub, "index.html").exists()) {
                return sub
            }
        }

        // Search recursively for the first index.html
        val found = unpackedDir.walkTopDown().firstOrNull { it.isFile && it.name.equals("index.html", ignoreCase = true) }
        return found?.parentFile ?: unpackedDir
    }

    private fun locateManifest(webRoot: File): File? {
        val directManifest = File(webRoot, "manifest.json")
        if (directManifest.exists()) return directManifest

        val webManifest = File(webRoot, "manifest.webmanifest")
        if (webManifest.exists()) return webManifest

        // Search for any manifest file inside webRoot
        return webRoot.walkTopDown().maxDepth(3).firstOrNull {
            it.isFile && (it.name.equals("manifest.json", ignoreCase = true) || it.name.equals("manifest.webmanifest", ignoreCase = true))
        }
    }

    private fun resolveAndCopyIcon(webRoot: File, pwaDir: File, manifestIconRelPath: String?): File? {
        val targetIconFile = File(pwaDir, "app_icon.webp")
        val candidates = ArrayList<File>()
        if (!manifestIconRelPath.isNullOrBlank()) {
            val candidate = File(webRoot, manifestIconRelPath).canonicalFile
            if (candidate.path.startsWith(webRoot.canonicalPath + File.separator)) candidates.add(candidate)
        }
        val commonNames = listOf(
            "icon.png", "icon-512.png", "icon-192.png", "icon.webp", "logo.png",
            "apple-touch-icon.png", "favicon.png"
        )
        commonNames.forEach { candidates.add(File(webRoot, it)) }
        webRoot.walkTopDown().maxDepth(3)
            .filter { it.isFile && it.extension.lowercase() in setOf("png", "webp", "jpg", "jpeg") }
            .take(20)
            .forEach { candidates.add(it) }
        for (candidate in candidates.distinct()) {
            if (candidate.isFile && PwaIconNormalizer.normalize(candidate, targetIconFile)) return targetIconFile
        }
        targetIconFile.delete()
        return null
    }

    private fun verifyStartUrl(webRoot: File, candidateUrl: String): String {
        val clean = candidateUrl.removePrefix("/").removePrefix("./")
        if (File(webRoot, clean).exists()) {
            return clean
        }
        if (File(webRoot, "index.html").exists()) {
            return "index.html"
        }
        return clean.ifBlank { "index.html" }
    }
}
