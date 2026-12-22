package com.example.feature.backup

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PwaBackupModuleTest {
    private fun createDistZip(file: File) {
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            zip.putNextEntry(ZipEntry("index.html"))
            zip.write("<html></html>".toByteArray())
            zip.closeEntry()
        }
    }

    private fun metadata(id: String = "test-id", customIcon: Boolean = false): JSONObject {
        val item = JSONObject()
            .put("id", id)
            .put("name", "Test PWA")
            .put("startUrl", "index.html")
            .put("scope", "/")
            .put("hasCustomIcon", customIcon)
            .put("packagePath", "pwas/$id/package.zip")
            .put("siteDataPath", "pwas/$id/site-data.json")
        if (customIcon) item.put("customIconPath", "pwas/$id/custom_icon.webp")
        return JSONObject()
            .put("schemaVersion", PwaBackupModule.SCHEMA_VERSION)
            .put("pwas", JSONArray().put(item))
    }

    @Test
    fun validatesSelectedPwaMetadataAndAllRequiredBinaryFiles() {
        val dist = File.createTempFile("pwa-dist", ".zip")
        val siteData = File.createTempFile("pwa-data", ".json")
        val icon = File.createTempFile("pwa-icon", ".webp")
        try {
            createDistZip(dist)
            siteData.writeText("""{"schemaVersion":1,"origin":"https://pwa-test-id.local","capturedAt":1}""")
            icon.writeBytes(byteArrayOf(4, 5, 6))
            val payload = metadata(customIcon = true)
            PwaBackupModule.validateBinaryEntries(
                payload,
                mapOf(
                    "pwas/test-id/package.zip" to dist,
                    "pwas/test-id/site-data.json" to siteData,
                    "pwas/test-id/custom_icon.webp" to icon
                )
            )
        } finally {
            dist.delete()
            siteData.delete()
            icon.delete()
        }
    }

    @Test
    fun rejectsMissingSiteDataEvenWhenDistPackageExists() {
        val dist = File.createTempFile("pwa-dist", ".zip")
        try {
            createDistZip(dist)
            assertThrows(IllegalArgumentException::class.java) {
                PwaBackupModule.validateBinaryEntries(
                    metadata(),
                    mapOf("pwas/test-id/package.zip" to dist)
                )
            }
        } finally {
            dist.delete()
        }
    }

    @Test
    fun rejectsUnsafePwaIdsAndDuplicateIds() {
        val unsafe = metadata("../escape")
        assertThrows(IllegalArgumentException::class.java) {
            PwaBackupModule.validateMetadata(unsafe)
        }

        val duplicate = metadata()
        duplicate.getJSONArray("pwas").put(duplicate.getJSONArray("pwas").getJSONObject(0))
        assertThrows(IllegalArgumentException::class.java) {
            PwaBackupModule.validateMetadata(duplicate)
        }
    }
}
