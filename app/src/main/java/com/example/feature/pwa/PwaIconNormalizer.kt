package com.example.feature.pwa

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Bounds-first PWA icon normalization. Large source artwork is sampled before decode,
 * then reduced to a compact 256px WebP so an imported icon cannot exhaust the bitmap cache.
 */
object PwaIconNormalizer {
    const val TARGET_SIZE_PX = 256
    const val MAX_SOURCE_BYTES = 64L * 1024L * 1024L
    const val MAX_OUTPUT_BYTES = 512L * 1024L
    private const val MAX_SOURCE_PIXELS = 100_000_000L

    fun normalize(source: File, destination: File): Boolean {
        if (!source.isFile || source.length() <= 0L || source.length() > MAX_SOURCE_BYTES) return false
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0 || width.toLong() * height.toLong() > MAX_SOURCE_PIXELS) return false

        var sample = 1
        val largest = max(width, height)
        while (largest / sample > TARGET_SIZE_PX * 2) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inDither = true
        }
        val decoded = try {
            BitmapFactory.decodeFile(source.absolutePath, options)
        } catch (_: Throwable) {
            null
        } ?: return false
        var fitted: Bitmap? = null
        val temp = File(destination.parentFile ?: destination.absoluteFile.parentFile, destination.name + ".tmp")
        return try {
            val scale = min(1f, TARGET_SIZE_PX.toFloat() / max(decoded.width, decoded.height).toFloat())
            val targetWidth = max(1, (decoded.width * scale).toInt())
            val targetHeight = max(1, (decoded.height * scale).toInt())
            fitted = if (targetWidth == decoded.width && targetHeight == decoded.height) {
                decoded
            } else {
                Bitmap.createScaledBitmap(decoded, targetWidth, targetHeight, true)
            }
            temp.parentFile?.mkdirs()
            FileOutputStream(temp).use { output ->
                check(fitted!!.compress(Bitmap.CompressFormat.WEBP, 84, output)) { "Unable to encode PWA icon" }
                output.flush()
                output.fd.sync()
            }
            check(temp.length() in 1..MAX_OUTPUT_BYTES) { "Normalized PWA icon exceeds the safe cache size" }
            if (destination.exists()) destination.delete()
            check(temp.renameTo(destination) || run {
                temp.copyTo(destination, overwrite = true)
                temp.delete()
                destination.isFile
            }) { "Unable to store normalized PWA icon" }
            true
        } catch (_: Throwable) {
            temp.delete()
            false
        } finally {
            if (fitted !== decoded) fitted?.recycle()
            decoded.recycle()
        }
    }
}
