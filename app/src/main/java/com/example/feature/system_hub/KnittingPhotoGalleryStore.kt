package com.example.feature.system_hub

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream

internal class KnittingPhotoGalleryStore(private val context: Context) {
    companion object {
        fun cleanAbandonedSessions(cacheDir: File) {
            val staleBefore = System.currentTimeMillis() - java.util.concurrent.TimeUnit.HOURS.toMillis(12)
            cacheDir.listFiles()?.filter {
                it.isDirectory && it.name.startsWith("knitting_session_") && it.lastModified() < staleBefore
            }?.forEach {
                try { it.deleteRecursively() } catch (_: Exception) { }
            }
        }
    }

    fun save(files: List<File>) {
        if (Build.VERSION.SDK_INT >= 29) {
            val resolver = context.contentResolver
            val inserted = mutableListOf<Uri>()
            try {
                files.forEachIndexed { index, file ->
                    val displayName = file.nameWithoutExtension + "_" + (index + 1) + ".jpg"
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Knitting Camera")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: throw IllegalStateException("MediaStore did not create an image entry")
                    inserted.add(uri)
                    resolver.openOutputStream(uri, "w")?.use { output ->
                        file.inputStream().use { input -> input.copyTo(output) }
                    } ?: throw IllegalStateException("Unable to open the destination image")
                    val published = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                    if (resolver.update(uri, published, null, null) <= 0) throw IllegalStateException("Unable to publish the saved image")
                }
            } catch (error: Exception) {
                inserted.forEach { try { resolver.delete(it, null, null) } catch (_: Exception) { } }
                throw error
            }
        } else {
            @Suppress("DEPRECATION")
            val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val directory = File(pictures, "Knitting Camera")
            if (!directory.exists() && !directory.mkdirs()) throw IllegalStateException("Cannot create Pictures/Knitting Camera")
            val written = mutableListOf<File>()
            try {
                files.forEach { source ->
                    val target = File(directory, source.name)
                    FileOutputStream(target).use { output ->
                        source.inputStream().use { input -> input.copyTo(output) }
                    }
                    written.add(target)
                }
                MediaScannerConnection.scanFile(
                    context,
                    written.map { it.absolutePath }.toTypedArray(),
                    Array(written.size) { "image/jpeg" },
                    null
                )
            } catch (error: Exception) {
                written.forEach { it.delete() }
                throw error
            }
        }
    }

}
