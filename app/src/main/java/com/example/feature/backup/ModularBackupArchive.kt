package com.example.feature.backup

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Versioned ZIP container for independently-restorable Vian World modules.
 *
 * Version 1 contains bounded JSON modules only. Version 2 adds declared, checksummed
 * binary entries for the optional PWA module. Binary entries are staged to disk while
 * parsing so large dist ZIPs are never accumulated in heap memory.
 */
object ModularBackupArchive {
    const val FORMAT_NAME = "vian-world-modular-backup"
    const val FORMAT_VERSION = 2

    const val MODULE_LAUNCHER = "launcher"
    const val MODULE_FIREWALL = "firewall"
    const val MODULE_SIDEBAR = "sidebar"
    const val MODULE_READER_SETTINGS = "reader_settings"
    const val MODULE_SCREEN_CAP = "screen_cap"
    const val MODULE_PWAS = "pwas"

    private const val MANIFEST_PATH = "manifest.json"
    private const val CHECKSUMS_PATH = "checksums.json"
    private const val MAX_ENTRIES = 128
    internal const val MAX_JSON_ENTRY_BYTES = 24 * 1024 * 1024
    private const val MAX_BINARY_ENTRY_BYTES = 256L * 1024L * 1024L
    private const val MAX_TOTAL_BYTES = 768L * 1024L * 1024L
    private const val MAX_COMPRESSION_RATIO = 2000L
    private const val COMPRESSION_RATIO_SLACK_BYTES = 1024L * 1024L

    private val modulePaths = linkedMapOf(
        MODULE_LAUNCHER to "launcher/launcher.json",
        MODULE_FIREWALL to "firewall/firewall.json",
        MODULE_SIDEBAR to "sidebar/sidebar.json",
        MODULE_READER_SETTINGS to "reader/reader-settings.json",
        MODULE_SCREEN_CAP to "screen-cap/screen-cap-settings.json",
        MODULE_PWAS to "pwa/pwa-index.json"
    )
    private val currentModuleSchemas = mapOf(
        MODULE_LAUNCHER to 2,
        MODULE_FIREWALL to 1,
        MODULE_SIDEBAR to 3,
        MODULE_READER_SETTINGS to 2,
        MODULE_SCREEN_CAP to 1,
        MODULE_PWAS to 1
    )

    private data class FileDigest(val sha256: String, val crc32: Long)

    data class Parsed(
        val applicationId: String,
        val appVersion: String,
        val versionCode: Long,
        val buildType: String,
        val createdAt: Long,
        val modules: Map<String, JSONObject>,
        val moduleSchemaVersions: Map<String, Int>,
        val binaryEntries: Map<String, File> = emptyMap(),
        val stagingDirectory: File? = null,
        val formatVersion: Int = 1
    ) : AutoCloseable {
        override fun close() {
            stagingDirectory?.deleteRecursively()
        }
    }

    fun write(
        output: OutputStream,
        applicationId: String,
        appVersion: String,
        versionCode: Long,
        buildType: String,
        payloads: Map<String, JSONObject>,
        binaryEntries: Map<String, File> = emptyMap()
    ) {
        require(applicationId.isNotBlank()) { "Application ID must not be blank" }
        require(payloads.isNotEmpty()) { "Select at least one backup module" }
        require(payloads.keys.all { it in modulePaths }) { "Unknown backup module" }
        require((MODULE_PWAS in payloads) == binaryEntries.isNotEmpty()) {
            "PWA metadata and its binary package/site-data entries must be included together"
        }

        val encodedPayloads = linkedMapOf<String, ByteArray>()
        var totalBytes = 0L
        payloads.toSortedMap().forEach { (moduleId, json) ->
            val bytes = json.toString().toByteArray(Charsets.UTF_8)
            require(bytes.isNotEmpty() && bytes.size <= MAX_JSON_ENTRY_BYTES) {
                "Invalid or oversized $moduleId backup payload"
            }
            encodedPayloads[modulePaths.getValue(moduleId)] = bytes
            totalBytes += bytes.size
        }

        require(binaryEntries.size <= MAX_ENTRIES - encodedPayloads.size - 2) { "Too many PWA binary entries" }
        val safeBinaryEntries = binaryEntries.toSortedMap()
        safeBinaryEntries.forEach { (path, file) ->
            require(isPwaBinaryPath(path) && isSafePath(path)) { "Invalid PWA backup entry path: $path" }
            require(file.isFile && file.length() in 1..MAX_BINARY_ENTRY_BYTES) {
                "Missing, empty or oversized PWA backup file: $path"
            }
            totalBytes += file.length()
        }
        require(totalBytes <= MAX_TOTAL_BYTES) { "Selected backup modules exceed the archive size limit" }

        val checksums = JSONObject()
        encodedPayloads.forEach { (path, bytes) -> checksums.put(path, sha256(bytes)) }
        val binaryDigests = safeBinaryEntries.mapValues { (_, file) -> digestFile(file) }
        binaryDigests.forEach { (path, digest) -> checksums.put(path, digest.sha256) }

        val modulesJson = JSONArray()
        payloads.keys.sorted().forEach { moduleId ->
            val descriptor = JSONObject()
                .put("id", moduleId)
                .put("schemaVersion", currentModuleSchemas.getValue(moduleId))
                .put("path", modulePaths.getValue(moduleId))
            if (moduleId == MODULE_PWAS) {
                val files = JSONArray()
                safeBinaryEntries.keys.forEach { files.put(it) }
                descriptor.put("files", files)
            }
            modulesJson.put(descriptor)
        }

        val formatVersion = if (binaryEntries.isNotEmpty()) FORMAT_VERSION else 1
        val manifest = JSONObject()
            .put("format", FORMAT_NAME)
            .put("formatVersion", formatVersion)
            .put("applicationId", applicationId)
            .put("appVersion", appVersion)
            .put("versionCode", versionCode)
            .put("buildType", buildType)
            .put("createdAt", System.currentTimeMillis())
            .put("modules", modulesJson)

        ZipOutputStream(output.buffered()).use { zip ->
            putEntry(zip, MANIFEST_PATH, manifest.toString().toByteArray(Charsets.UTF_8))
            encodedPayloads.forEach { (path, bytes) -> putEntry(zip, path, bytes) }
            safeBinaryEntries.forEach { (path, file) ->
                putFileEntry(zip, path, file, binaryDigests.getValue(path))
            }
            putEntry(zip, CHECKSUMS_PATH, checksums.toString().toByteArray(Charsets.UTF_8))
            zip.finish()
        }
    }

    fun read(
        input: InputStream,
        expectedApplicationId: String,
        stagingRoot: File? = null
    ): Parsed {
        val root = stagingRoot ?: File(System.getProperty("java.io.tmpdir") ?: ".", "vian-backup-staging")
        if (!root.exists()) require(root.mkdirs() || root.isDirectory) { "Unable to create backup staging directory" }
        val stagingDir = File(root, "archive-\${UUID.randomUUID()}")
        require(stagingDir.mkdirs()) { "Unable to create temporary backup staging directory" }

        try {
            val jsonEntries = linkedMapOf<String, ByteArray>()
            val binaryEntries = linkedMapOf<String, File>()
            val entryHashes = linkedMapOf<String, String>()
            var totalBytes = 0L
            var entryCount = 0

            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount++
                    require(entryCount <= MAX_ENTRIES) { "Too many backup ZIP entries" }
                    require(!entry.isDirectory) { "Directory entries are not allowed in a backup" }
                    require(isSafePath(entry.name)) { "Unsafe ZIP entry path" }
                    require(entry.name in allowedJsonPaths() || isPwaBinaryPath(entry.name)) {
                        "Unexpected backup entry: \${entry.name}"
                    }
                    require(!jsonEntries.containsKey(entry.name) && !binaryEntries.containsKey(entry.name)) {
                        "Duplicate ZIP entry: \${entry.name}"
                    }

                    val isBinary = isPwaBinaryPath(entry.name)
                    val limit = if (isBinary) MAX_BINARY_ENTRY_BYTES else MAX_JSON_ENTRY_BYTES.toLong()
                    if (entry.size >= 0L) require(entry.size <= limit) { "ZIP entry exceeds size limit" }

                    val hash: String
                    val size: Long
                    if (isBinary) {
                        val file = File(stagingDir, entry.name)
                        file.parentFile?.mkdirs()
                        val result = readBoundedToFile(zip, file, limit)
                        hash = result.first
                        size = result.second
                        binaryEntries[entry.name] = file
                    } else {
                        val bytes = readBounded(zip, limit.toInt())
                        hash = sha256(bytes)
                        size = bytes.size.toLong()
                        jsonEntries[entry.name] = bytes
                    }
                    totalBytes += size
                    require(totalBytes <= MAX_TOTAL_BYTES) { "Backup archive is too large" }
                    zip.closeEntry()
                    val compressedSize = entry.compressedSize
                    if (compressedSize > 0L) {
                        val allowedExpandedSize = compressedSize * MAX_COMPRESSION_RATIO + COMPRESSION_RATIO_SLACK_BYTES
                        require(size <= allowedExpandedSize) { "ZIP entry compression ratio is too high" }
                    }
                    entryHashes[entry.name] = hash
                }
            }

            val manifestBytes = jsonEntries[MANIFEST_PATH] ?: error("Backup manifest is missing")
            val checksumBytes = jsonEntries[CHECKSUMS_PATH] ?: error("Backup checksums are missing")
            val manifest = JSONObject(String(manifestBytes, Charsets.UTF_8))
            require(manifest.optString("format") == FORMAT_NAME) { "This is not a Vian World backup" }
            val applicationId = manifest.optString("applicationId")
            require(applicationId == expectedApplicationId) {
                "This backup belongs to a different application: $applicationId"
            }
            val version = manifest.optInt("formatVersion", -1)
            require(version in 1..FORMAT_VERSION) { "Unsupported backup format version: $version" }

            val moduleArray = manifest.optJSONArray("modules") ?: error("Backup module list is missing")
            require(moduleArray.length() in 1..modulePaths.size) { "Invalid backup module count" }

            val declared = linkedMapOf<String, Int>()
            val expectedPayloadPaths = linkedSetOf<String>()
            val expectedBinaryPaths = linkedSetOf<String>()
            for (index in 0 until moduleArray.length()) {
                val item = moduleArray.optJSONObject(index) ?: error("Invalid module descriptor")
                val id = item.optString("id")
                require(id in modulePaths) { "Unknown module in backup: $id" }
                require(!declared.containsKey(id)) { "Duplicate module descriptor: $id" }
                val schemaVersion = item.optInt("schemaVersion", -1)
                require(schemaVersion in 1..currentModuleSchemas.getValue(id)) {
                    "Unsupported $id module schema: $schemaVersion"
                }
                val path = item.optString("path")
                require(path == modulePaths[id]) { "Invalid payload path for $id" }
                declared[id] = schemaVersion
                expectedPayloadPaths.add(path)

                val files = item.optJSONArray("files") ?: JSONArray()
                if (id == MODULE_PWAS) {
                    require(version >= 2 && files.length() > 0) { "PWA module is missing its binary file list" }
                    for (fileIndex in 0 until files.length()) {
                        val binaryPath = files.optString(fileIndex)
                        require(isSafePath(binaryPath) && isPwaBinaryPath(binaryPath)) {
                            "Invalid PWA binary path in manifest"
                        }
                        require(expectedBinaryPaths.add(binaryPath)) { "Duplicate PWA binary path" }
                    }
                } else {
                    require(files.length() == 0) { "Unexpected binary files declared for $id" }
                }
            }

            require((MODULE_PWAS in declared) == expectedBinaryPaths.isNotEmpty()) {
                "PWA module descriptor and binary entries do not match"
            }
            val expectedEntries = expectedPayloadPaths + expectedBinaryPaths + setOf(MANIFEST_PATH, CHECKSUMS_PATH)
            require(jsonEntries.keys + binaryEntries.keys == expectedEntries) {
                "Archive entries do not match the manifest"
            }
            require(binaryEntries.keys == expectedBinaryPaths) { "PWA binary entries do not match the manifest" }

            val checksums = JSONObject(String(checksumBytes, Charsets.UTF_8))
            require(checksums.length() == expectedPayloadPaths.size + expectedBinaryPaths.size) {
                "Invalid checksum list"
            }
            for (path in expectedPayloadPaths + expectedBinaryPaths) {
                val expectedHash = checksums.optString(path)
                require(expectedHash.matches(Regex("^[a-f0-9]{64}$"))) { "Invalid checksum for $path" }
                val actualHash = entryHashes[path] ?: error("Checksum target missing: $path")
                require(constantTimeEquals(expectedHash, actualHash)) { "Checksum mismatch for $path" }
            }

            val payloads = linkedMapOf<String, JSONObject>()
            for ((id, schemaVersion) in declared) {
                val path = modulePaths.getValue(id)
                val bytes = jsonEntries[path] ?: error("Payload missing for $id")
                val payload = JSONObject(String(bytes, Charsets.UTF_8))
                val payloadSchema = when (id) {
                    MODULE_LAUNCHER -> payload.optInt("schema_version", -1)
                    else -> payload.optInt("schemaVersion", -1)
                }
                require(payloadSchema == schemaVersion) {
                    "The $id payload schema does not match its manifest descriptor"
                }
                payloads[id] = payload
            }

            return Parsed(
                applicationId = applicationId,
                appVersion = manifest.optString("appVersion", "unknown"),
                versionCode = manifest.optLong("versionCode", -1L),
                buildType = manifest.optString("buildType", "unknown"),
                createdAt = manifest.optLong("createdAt", 0L),
                modules = payloads,
                moduleSchemaVersions = declared,
                binaryEntries = binaryEntries,
                stagingDirectory = stagingDir,
                formatVersion = version
            )
        } catch (failure: Throwable) {
            stagingDir.deleteRecursively()
            throw failure
        }
    }

    private fun allowedJsonPaths(): Set<String> =
        modulePaths.values.toSet() + setOf(MANIFEST_PATH, CHECKSUMS_PATH)

    private fun isPwaBinaryPath(path: String): Boolean =
        path.matches(Regex("^pwas/[A-Za-z0-9_-]{1,64}/(package\\.zip|site-data\\.json|custom_icon\\.webp)$"))

    private fun isSafePath(path: String): Boolean {
        if (path.isBlank() || path.startsWith("/") || path.startsWith("\\")) return false
        if (path.contains('\\')) return false
        val parts = path.split('/')
        return parts.none { it.isBlank() || it == "." || it == ".." } && !path.contains(':')
    }

    private fun readBounded(input: InputStream, limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var count = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            count += read
            require(count <= limit) { "ZIP entry exceeds size limit" }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun readBoundedToFile(input: InputStream, file: File, limit: Long): Pair<String, Long> {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        FileOutputStream(file).use { output ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                require(total <= limit) { "PWA backup file exceeds size limit" }
                output.write(buffer, 0, read)
                digest.update(buffer, 0, read)
            }
            output.flush()
            output.fd.sync()
        }
        return digest.digest().toHex() to total
    }

    private fun putEntry(zip: ZipOutputStream, path: String, bytes: ByteArray) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(bytes)
        zip.closeEntry()
    }

    private fun putFileEntry(zip: ZipOutputStream, path: String, file: File, expected: FileDigest) {
        val digest = MessageDigest.getInstance("SHA-256")
        val writtenCrc = java.util.zip.CRC32()
        val storeWithoutDeflate = path.endsWith("/package.zip")
        if (storeWithoutDeflate) {
            zip.putNextEntry(
                ZipEntry(path).apply {
                    method = ZipEntry.STORED
                    size = file.length()
                    compressedSize = file.length()
                    crc = expected.crc32
                }
            )
        } else {
            zip.putNextEntry(ZipEntry(path))
        }
        FileInputStream(file).buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                zip.write(buffer, 0, read)
                digest.update(buffer, 0, read)
                writtenCrc.update(buffer, 0, read)
            }
        }
        zip.closeEntry()
        require(constantTimeEquals(expected.sha256, digest.digest().toHex())) {
            "PWA backup file changed while the archive was being written: $path"
        }
        if (storeWithoutDeflate) {
            require(expected.crc32 == writtenCrc.value) { "PWA dist ZIP changed while the archive was being written: $path" }
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    private fun digestFile(file: File): FileDigest {
        val digest = MessageDigest.getInstance("SHA-256")
        val crc = java.util.zip.CRC32()
        FileInputStream(file).buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
                crc.update(buffer, 0, read)
            }
        }
        return FileDigest(digest.digest().toHex(), crc.value)
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it) }

    private fun constantTimeEquals(left: String, right: String): Boolean {
        if (left.length != right.length) return false
        var diff = 0
        for (index in left.indices) diff = diff or (left[index].code xor right[index].code)
        return diff == 0
    }
}
