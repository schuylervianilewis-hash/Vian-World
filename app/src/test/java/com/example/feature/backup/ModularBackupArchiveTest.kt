package com.example.feature.backup

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ModularBackupArchiveTest {
    @Test
    fun roundTripsIndependentlySelectedModules() {
        val output = ByteArrayOutputStream()
        ModularBackupArchive.write(
            output,
            "com.example.vianworld.test",
            "test-version",
            42L,
            "debug",
            mapOf(
                ModularBackupArchive.MODULE_LAUNCHER to JSONObject().put("schema_version", 2),
                ModularBackupArchive.MODULE_SIDEBAR to JSONObject().put("schemaVersion", 3),
                ModularBackupArchive.MODULE_READER_SETTINGS to JSONObject().put("schemaVersion", 2).put("trackerBooks", org.json.JSONArray()),
                ModularBackupArchive.MODULE_SCREEN_CAP to JSONObject()
                    .put("schemaVersion", 1)
                    .put("saveLocation", "Default (Pictures/Screenshots)")
                    .put("screenshotDelaySeconds", 2)
                    .put("recordQuality", 720)
                    .put("recordAudio", false)
            )
        )

        val parsed = ModularBackupArchive.read(ByteArrayInputStream(output.toByteArray()), "com.example.vianworld.test")

        assertEquals("com.example.vianworld.test", parsed.applicationId)
        assertEquals("test-version", parsed.appVersion)
        assertEquals(42L, parsed.versionCode)
        assertEquals("debug", parsed.buildType)
        assertEquals(setOf("launcher", "sidebar", "reader_settings", "screen_cap"), parsed.modules.keys)
        assertEquals(2, parsed.modules.getValue("launcher").getInt("schema_version"))
        assertEquals(3, parsed.moduleSchemaVersions.getValue("sidebar"))
        assertEquals(2, parsed.moduleSchemaVersions.getValue("reader_settings"))
        assertEquals(1, parsed.moduleSchemaVersions.getValue("screen_cap"))
    }


    @Test
    fun roundTripsVersionTwoPwaBinaryEntriesWithoutDeflatingOriginalDistZip() {
        val packageFile = File.createTempFile("vian-pwa-dist", ".zip")
        val siteDataFile = File.createTempFile("vian-pwa-data", ".json")
        val distBytes = ByteArray(32_768) { index -> (index % 251).toByte() }
        val siteDataBytes = """{"schemaVersion":1,"origin":"https://pwa-test-id.local","localStorage":[]}"""
            .toByteArray(StandardCharsets.UTF_8)
        packageFile.writeBytes(distBytes)
        siteDataFile.writeBytes(siteDataBytes)
        val payload = JSONObject()
            .put("schemaVersion", 1)
            .put("pwas", org.json.JSONArray().put(
                JSONObject()
                    .put("id", "test-id")
                    .put("name", "Test PWA")
                    .put("startUrl", "index.html")
                    .put("scope", "/")
                    .put("hasCustomIcon", false)
                    .put("packagePath", "pwas/test-id/package.zip")
                    .put("siteDataPath", "pwas/test-id/site-data.json")
            ))
        val output = ByteArrayOutputStream()
        try {
            ModularBackupArchive.write(
                output,
                "com.example.vianworld.test",
                "test-version",
                42L,
                "debug",
                mapOf(ModularBackupArchive.MODULE_PWAS to payload),
                mapOf(
                    "pwas/test-id/package.zip" to packageFile,
                    "pwas/test-id/site-data.json" to siteDataFile
                )
            )

            val zip = ZipInputStream(ByteArrayInputStream(output.toByteArray()))
            var packageMethod = -1
            zip.use {
                while (true) {
                    val entry = it.nextEntry ?: break
                    if (entry.name == "pwas/test-id/package.zip") packageMethod = entry.method
                    it.closeEntry()
                }
            }
            assertEquals(ZipEntry.STORED, packageMethod)

            val parsed = ModularBackupArchive.read(
                ByteArrayInputStream(output.toByteArray()),
                "com.example.vianworld.test"
            )
            try {
                assertEquals(2, parsed.formatVersion)
                assertEquals(setOf(ModularBackupArchive.MODULE_PWAS), parsed.modules.keys)
                assertEquals(
                    distBytes.toList(),
                    parsed.binaryEntries.getValue("pwas/test-id/package.zip").readBytes().toList()
                )
                assertEquals(
                    siteDataBytes.toList(),
                    parsed.binaryEntries.getValue("pwas/test-id/site-data.json").readBytes().toList()
                )
            } finally {
                val staging = parsed.stagingDirectory
                parsed.close()
                assertTrue(staging == null || !staging.exists())
            }
        } finally {
            packageFile.delete()
            siteDataFile.delete()
        }
    }

    @Test
    fun rejectsPwaModuleWhenBinaryEntriesAreNotDeclared() {
        val failure = runCatching {
            ModularBackupArchive.write(
                ByteArrayOutputStream(),
                "com.example.vianworld.test",
                "test-version",
                1L,
                "debug",
                mapOf(
                    ModularBackupArchive.MODULE_PWAS to JSONObject()
                        .put("schemaVersion", 1)
                        .put("pwas", org.json.JSONArray())
                )
            )
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    @Test
    fun rejectsUnexpectedZipPathBeforeReturningPayloads() {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("../outside.json"))
            zip.write("{}".toByteArray())
            zip.closeEntry()
        }

        val failure = runCatching {
            ModularBackupArchive.read(ByteArrayInputStream(output.toByteArray()), "com.example.vianworld.test")
        }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
    }

    @Test
    fun rejectsArchiveWithoutRequiredManifest() {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("launcher/launcher.json"))
            zip.write("{}".toByteArray())
            zip.closeEntry()
        }

        val failure = runCatching {
            ModularBackupArchive.read(ByteArrayInputStream(output.toByteArray()), "com.example.vianworld.test")
        }.exceptionOrNull()

        assertTrue(failure != null)
    }
}
