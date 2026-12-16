package com.example.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * High-performance, low-latency icon cache manager.
 * Downsamples installed application icons into compact (48x48 / 64x64) WebP files on disk.
 * Eliminates synchronous main-thread PackageManager Binder IPC delays during overlay gestures.
 */
object IconCacheManager {

    private const val TAG = "IconCacheManager"
    private const val CACHE_DIR_NAME = "icons_webp_cache"
    private const val TARGET_ICON_SIZE_DP = 48

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    
    // In-memory memory cache capped at ~1.5MB max
    private val memoryCache = object : LruCache<String, Bitmap>(100) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    private var isInitialized = false

    fun init(context: Context) {
        if (isInitialized) return
        isInitialized = true

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }

        try {
            val appContext = context.applicationContext
            appContext.registerReceiver(object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    val pkgName = intent?.data?.schemeSpecificPart ?: return
                    when (intent.action) {
                        Intent.ACTION_PACKAGE_REMOVED -> {
                            evictIcon(appContext, pkgName)
                        }
                        Intent.ACTION_PACKAGE_ADDED, Intent.ACTION_PACKAGE_REPLACED -> {
                            scope.launch {
                                cachePackageIcon(appContext, pkgName)
                            }
                        }
                    }
                }
            }, filter)
        } catch (e: Exception) {
            LogKeeper.writeLog(TAG, "Error registering package receiver: ${e.message}")
        }
    }

    fun getCacheDir(context: Context): File {
        val dir = File(context.filesDir, CACHE_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun getIconFile(context: Context, packageName: String): File {
        val safeName = packageName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(getCacheDir(context), "$safeName.webp")
    }

    fun captureAndSavePackageIcon(context: Context, packageName: String): String? {
        val file = getIconFile(context, packageName)
        if (file.exists() && file.length() > 0) {
            return file.absolutePath
        }
        val bmp = cachePackageIcon(context, packageName)
        return if (bmp != null) file.absolutePath else null
    }

    fun captureAndSaveLinkIcon(context: Context, uuid: String, iconResId: Int = com.example.R.drawable.ic_language): String? {
        try {
            val safeName = "link_${uuid.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
            val file = File(getCacheDir(context), "$safeName.webp")
            if (file.exists() && file.length() > 0) {
                return file.absolutePath
            }
            val drawable = androidx.core.content.ContextCompat.getDrawable(context, iconResId) ?: return null
            val downsampled = downsampleDrawable(context, drawable) ?: return null
            FileOutputStream(file).use { out ->
                downsampled.compress(Bitmap.CompressFormat.WEBP, 85, out)
            }
            val squircle = SquircleHelper.toSquircleBitmap(downsampled)
            memoryCache.put("link:$uuid", squircle)
            return file.absolutePath
        } catch (e: Exception) {
            return null
        }
    }

    fun saveLinkIconBitmap(context: Context, uuid: String, bitmap: Bitmap): String? {
        return try {
            val safeName = "link_${uuid.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.webp"
            val file = File(getCacheDir(context), safeName)
            val density = context.resources.displayMetrics.density
            val targetPx = Math.round(TARGET_ICON_SIZE_DP * density).coerceIn(48, 144)
            val fitted = fitBitmapInsideSquare(bitmap, targetPx)
            try {
                FileOutputStream(file).use { out ->
                    if (!fitted.compress(Bitmap.CompressFormat.WEBP, 90, out)) return null
                }
                val squircle = SquircleHelper.toSquircleBitmap(fitted)
                evictLinkIcon(uuid)
                memoryCache.put("link:$uuid", squircle)
                file.absolutePath
            } finally {
                fitted.recycle()
            }
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    fun getPwaIcon(context: Context, pwaId: String, iconPath: String? = null): Bitmap? {
        val cacheKey = "pwa:$pwaId"
        memoryCache.get(cacheKey)?.let { return it }
        val path = iconPath ?: com.example.feature.sidebar.ElementMetadataStore.get(context, cacheKey)?.iconPath
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.isFile || file.length() <= 0L) return null
        return try {
            val density = context.resources.displayMetrics.density
            val targetPx = Math.round(TARGET_ICON_SIZE_DP * density).coerceIn(48, 144)
            val decoded = decodeIconFile(file, targetPx) ?: return null
            val squircle = SquircleHelper.toSquircleBitmap(decoded)
            if (decoded !== squircle) decoded.recycle()
            memoryCache.put(cacheKey, squircle)
            squircle
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    fun putPwaIcon(pwaId: String, bitmap: Bitmap) {
        if (bitmap.isRecycled) return
        val targetPx = maxOf(48, minOf(128, maxOf(bitmap.width, bitmap.height)))
        val fitted = fitBitmapInsideSquare(bitmap, targetPx)
        val squircle = try {
            SquircleHelper.toSquircleBitmap(fitted)
        } finally {
            fitted.recycle()
        }
        memoryCache.put("pwa:$pwaId", squircle)
    }

    fun evictPwaIcon(pwaId: String) {
        memoryCache.remove("pwa:$pwaId")
    }

    fun evictLinkIcon(uuid: String) {
        memoryCache.remove("link:$uuid")
    }

    fun evictCustomIcon(targetId: String) {
        memoryCache.remove("custom_$targetId")
        memoryCache.remove(targetId)
    }

    fun deleteLinkIconFiles(context: Context, uuid: String) {
        val safe = uuid.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        getCacheDir(context).listFiles()?.filter {
            it.isFile && (it.name == "link_$safe.webp" || (it.name.startsWith("link_${safe}_site_") && it.name.endsWith(".webp")))
        }?.forEach { it.delete() }
        getCustomIconFile(context, "link:$uuid").delete()
        evictLinkIcon(uuid)
        evictCustomIcon("link:$uuid")
    }

    internal data class IconFitDimensions(
        val width: Int,
        val height: Int,
        val left: Float,
        val top: Float
    )

    internal fun calculateSampleSize(sourceWidth: Int, sourceHeight: Int, targetPx: Int): Int {
        if (sourceWidth <= 0 || sourceHeight <= 0 || targetPx <= 0) return 1
        val largestSide = maxOf(sourceWidth, sourceHeight)
        var sampleSize = 1
        while (largestSide / sampleSize > targetPx * 2 && sampleSize < 65_536) sampleSize *= 2
        return sampleSize
    }

    internal fun calculateFitDimensions(sourceWidth: Int, sourceHeight: Int, targetPx: Int): IconFitDimensions {
        require(sourceWidth > 0 && sourceHeight > 0 && targetPx > 0)
        val scale = minOf(targetPx.toFloat() / sourceWidth, targetPx.toFloat() / sourceHeight)
        val width = (sourceWidth * scale).toInt().coerceAtLeast(1)
        val height = (sourceHeight * scale).toInt().coerceAtLeast(1)
        return IconFitDimensions(width, height, (targetPx - width) / 2f, (targetPx - height) / 2f)
    }

    private fun fitBitmapInsideSquare(source: Bitmap, targetPx: Int): Bitmap {
        val fit = calculateFitDimensions(source.width, source.height, targetPx)
        return Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888).also { output ->
            Canvas(output).drawBitmap(
                source,
                null,
                RectF(fit.left, fit.top, fit.left + fit.width, fit.top + fit.height),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
        }
    }

    fun decodeIconFileForDisplay(context: Context, file: File): Bitmap? {
        val targetPx = Math.round(TARGET_ICON_SIZE_DP * context.resources.displayMetrics.density).coerceIn(48, 144)
        return decodeIconFile(file, targetPx)
    }

    fun decodeIconUriForDisplay(context: Context, uri: android.net.Uri): Bitmap? {
        val targetPx = Math.round(TARGET_ICON_SIZE_DP * context.resources.displayMetrics.density).coerceIn(48, 144)
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                ?: return null
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val sampled = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(
                    stream,
                    null,
                    BitmapFactory.Options().apply {
                        inSampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, targetPx)
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                )
            } ?: return null
            try {
                fitBitmapInsideSquare(sampled, targetPx)
            } finally {
                sampled.recycle()
            }
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeIconFile(file: File, targetPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val sampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, targetPx)
        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        ) ?: return null
        try {
            return fitBitmapInsideSquare(decoded, targetPx)
        } finally {
            decoded.recycle()
        }
    }

    fun isLegacyLinkIconPath(context: Context, uuid: String, path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val safe = uuid.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val legacyFile = File(getCacheDir(context), "link_$safe.webp")
        return runCatching { File(path).canonicalFile == legacyFile.canonicalFile }.getOrDefault(false)
    }

    fun getLinkIcon(context: Context, uuid: String, iconPath: String? = null): Bitmap? {
        val cacheKey = "link:$uuid"
        val path = iconPath ?: com.example.feature.sidebar.ElementMetadataStore.get(context, cacheKey)?.iconPath
        if (isLegacyLinkIconPath(context, uuid, path)) {
            memoryCache.remove(cacheKey)
            return null
        }
        if (path.isNullOrBlank()) {
            memoryCache.remove(cacheKey)
            return null
        }
        val file = File(path)
        if (!file.isFile || file.length() <= 0L) {
            memoryCache.remove(cacheKey)
            return null
        }
        memoryCache.get(cacheKey)?.let { return it }
        return try {
            val density = context.resources.displayMetrics.density
            val targetPx = Math.round(TARGET_ICON_SIZE_DP * density).coerceIn(48, 144)
            val decoded = decodeIconFile(file, targetPx) ?: return null
            val squircle = SquircleHelper.toSquircleBitmap(decoded)
            if (decoded !== squircle) decoded.recycle()
            memoryCache.put(cacheKey, squircle)
            squircle
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    fun getCustomIcon(context: Context, targetId: String): Bitmap? {
        val cacheKey = "custom_$targetId"
        memoryCache.get(cacheKey)?.let { return it }

        val file = getCustomIconFile(context, targetId)
        if (!file.isFile || file.length() <= 0L) return null
        return try {
            val density = context.resources.displayMetrics.density
            val targetPx = Math.round(TARGET_ICON_SIZE_DP * density).coerceIn(48, 144)
            val decoded = decodeIconFile(file, targetPx) ?: return null
            val squircle = SquircleHelper.toSquircleBitmap(decoded)
            if (decoded !== squircle) decoded.recycle()
            memoryCache.put(cacheKey, squircle)
            squircle
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    fun getCachedBitmap(context: Context, packageName: String): Bitmap? {
        // 1. Fast memory lookup
        memoryCache.get(packageName)?.let { return it }

        // 2. Fast disk lookup
        val file = getIconFile(context, packageName)
        if (file.exists() && file.length() > 0) {
            try {
                val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                if (bitmap != null) {
                    memoryCache.put(packageName, bitmap)
                    return bitmap
                }
            } catch (e: Exception) {
                // Corrupted file, delete
                file.delete()
            }
        }
        return null
    }

    suspend fun getOrLoadBitmap(context: Context, packageName: String): Bitmap? = withContext(Dispatchers.IO) {
        getCachedBitmap(context, packageName)?.let { return@withContext it }
        return@withContext cachePackageIcon(context, packageName)
    }

    private fun cachePackageIcon(context: Context, packageName: String): Bitmap? {
        try {
            val pm = context.packageManager
            val drawable = pm.getApplicationIcon(packageName)
            val downsampled = downsampleDrawable(context, drawable) ?: return null
            
            // Save to disk as WebP
            val file = getIconFile(context, packageName)
            FileOutputStream(file).use { out ->
                downsampled.compress(Bitmap.CompressFormat.WEBP, 85, out)
            }
            memoryCache.put(packageName, downsampled)
            return downsampled
        } catch (e: Exception) {
            return null
        }
    }

    fun downsampleDrawable(context: Context, drawable: Drawable): Bitmap? {
        val density = context.resources.displayMetrics.density
        val targetPx = Math.round(TARGET_ICON_SIZE_DP * density).coerceIn(48, 128)

        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val bmp = drawable.bitmap
            if (bmp.width <= targetPx && bmp.height <= targetPx) {
                return bmp
            }
            return Bitmap.createScaledBitmap(bmp, targetPx, targetPx, true)
        }

        return try {
            val w = if (drawable.intrinsicWidth > 0) minOf(drawable.intrinsicWidth, targetPx) else targetPx
            val h = if (drawable.intrinsicHeight > 0) minOf(drawable.intrinsicHeight, targetPx) else targetPx
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            if (bitmap.width != targetPx || bitmap.height != targetPx) {
                Bitmap.createScaledBitmap(bitmap, targetPx, targetPx, true)
            } else {
                bitmap
            }
        } catch (e: Exception) {
            null
        }
    }

    fun getCustomIconFile(context: Context, targetId: String): File {
        val safeName = targetId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val customDir = File(context.filesDir, "custom_icons")
        if (!customDir.exists()) {
            customDir.mkdirs()
        }
        return File(customDir, "$safeName.webp")
    }

    /**
     * Promotes a staged custom icon to its stable element ID after the owning editor commits.
     * The source is retained until the caller explicitly removes it, allowing cancellation to
     * leave the previously assigned icon untouched.
     */
    fun copyCustomIcon(context: Context, sourceId: String, targetId: String): Boolean {
        val source = getCustomIconFile(context, sourceId)
        if (!source.isFile || source.length() <= 0L) return false
        val target = getCustomIconFile(context, targetId)
        val temp = File(target.parentFile, target.name + ".tmp")
        return try {
            source.copyTo(temp, overwrite = true)
            FileOutputStream(temp, true).use { it.fd.sync() }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            evictCustomIcon(targetId)
            true
        } catch (e: Exception) {
            LogKeeper.writeLog(TAG, "Unable to promote staged icon $sourceId -> $targetId: ${e.message}")
            temp.delete()
            false
        }
    }

    fun removeCustomIcon(context: Context, targetId: String) {
        getCustomIconFile(context, targetId).delete()
        evictCustomIcon(targetId)
    }

    suspend fun saveCustomIconFromBitmap(context: Context, targetId: String, sourceBitmap: Bitmap): Bitmap? =
        withContext(Dispatchers.IO) {
            var fitted: Bitmap? = null
            val file = getCustomIconFile(context, targetId)
            val tempFile = File(file.parentFile, file.name + ".tmp")
            try {
                val targetPx = Math.round(TARGET_ICON_SIZE_DP * context.resources.displayMetrics.density).coerceIn(48, 128)
                val scale = minOf(1f, targetPx.toFloat() / maxOf(sourceBitmap.width, sourceBitmap.height))
                val width = (sourceBitmap.width * scale).toInt().coerceAtLeast(1)
                val height = (sourceBitmap.height * scale).toInt().coerceAtLeast(1)
                fitted = (if (width != sourceBitmap.width || height != sourceBitmap.height) {
                    Bitmap.createScaledBitmap(sourceBitmap, width, height, true)
                } else {
                    sourceBitmap.copy(Bitmap.Config.ARGB_8888, false)
                }) ?: return@withContext null

                FileOutputStream(tempFile).use { output ->
                    if (!fitted!!.compress(Bitmap.CompressFormat.WEBP, 90, output)) {
                        throw IllegalStateException("Bitmap encoder rejected the selected app icon")
                    }
                    output.fd.sync()
                }
                if (!tempFile.renameTo(file)) {
                    tempFile.copyTo(file, overwrite = true)
                    tempFile.delete()
                }

                val sourceForDisplay = fitted!!
                val displayBitmap = SquircleHelper.toSquircleBitmap(sourceForDisplay)
                if (displayBitmap !== sourceForDisplay) sourceForDisplay.recycle()
                fitted = null
                evictCustomIcon(targetId)
                memoryCache.put("custom_$targetId", displayBitmap)
                memoryCache.put(targetId, displayBitmap)
                displayBitmap
            } catch (e: OutOfMemoryError) {
                LogKeeper.writeLog(TAG, "Out of memory saving selected app icon for $targetId")
                null
            } catch (e: Exception) {
                LogKeeper.writeLog(TAG, "Error saving selected app icon: ${e.message}")
                null
            } finally {
                fitted?.recycle()
                if (tempFile.exists()) tempFile.delete()
            }
        }

    suspend fun saveCustomIconFromUri(context: Context, targetId: String, uri: android.net.Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            var sampled: Bitmap? = null
            var fitted: Bitmap? = null
            val file = getCustomIconFile(context, targetId)
            val tempFile = File(file.parentFile, file.name + ".tmp")
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    ?: return@withContext null
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

                val targetPx = Math.round(TARGET_ICON_SIZE_DP * context.resources.displayMetrics.density).coerceIn(48, 128)
                sampled = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(
                        stream,
                        null,
                        BitmapFactory.Options().apply {
                            inSampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, targetPx)
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        }
                    )
                } ?: return@withContext null

                fitted = fitBitmapInsideSquare(sampled!!, targetPx)
                sampled!!.recycle()
                sampled = null

                FileOutputStream(tempFile).use { output ->
                    if (!fitted!!.compress(Bitmap.CompressFormat.WEBP, 85, output)) {
                        throw IllegalStateException("Bitmap encoder rejected the selected icon")
                    }
                    output.fd.sync()
                }
                if (!tempFile.renameTo(file)) {
                    tempFile.copyTo(file, overwrite = true)
                    tempFile.delete()
                }

                val squircle = SquircleHelper.toSquircleBitmap(fitted!!)
                fitted!!.recycle()
                fitted = null
                evictCustomIcon(targetId)
                memoryCache.put("custom_$targetId", squircle)
                memoryCache.put(targetId, squircle)
                squircle
            } catch (e: OutOfMemoryError) {
                LogKeeper.writeLog(TAG, "Out of memory saving custom icon for $targetId")
                null
            } catch (e: Exception) {
                LogKeeper.writeLog(TAG, "Error saving custom icon: ${e.message}")
                null
            } finally {
                sampled?.recycle()
                fitted?.recycle()
                if (tempFile.exists()) tempFile.delete()
            }
        }

    /**
     * Copies an installed app's launcher icon into an independent Sidebar-owned file.
     * The file is keyed by the Sidebar target ID, never by the source package name, so
     * uninstalling or updating the source app cannot remove the assigned icon.
     */
    suspend fun saveCustomIconFromPackage(
        context: Context,
        targetId: String,
        sourcePackageName: String
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val drawable = context.packageManager.getApplicationIcon(sourcePackageName)
            val maxPx = Math.round(TARGET_ICON_SIZE_DP * context.resources.displayMetrics.density)
                .coerceIn(48, 128)
            val sourceWidth = drawable.intrinsicWidth.takeIf { it > 0 } ?: maxPx
            val sourceHeight = drawable.intrinsicHeight.takeIf { it > 0 } ?: maxPx
            val scale = minOf(1f, maxPx.toFloat() / maxOf(sourceWidth, sourceHeight))
            val width = (sourceWidth * scale).toInt().coerceAtLeast(1)
            val height = (sourceHeight * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).also { canvas ->
                drawable.setBounds(0, 0, width, height)
                drawable.draw(canvas)
            }

            val file = getCustomIconFile(context, targetId)
            val tempFile = File(file.parentFile, "${file.name}.tmp")
            try {
                FileOutputStream(tempFile).use { output ->
                    if (!bitmap.compress(Bitmap.CompressFormat.WEBP, 90, output)) {
                        throw IllegalStateException("Bitmap encoder rejected the app icon")
                    }
                    output.fd.sync()
                }
                if (!tempFile.renameTo(file)) {
                    tempFile.copyTo(file, overwrite = true)
                    tempFile.delete()
                }
            } catch (error: Exception) {
                tempFile.delete()
                throw error
            }
            val displayBitmap = SquircleHelper.toSquircleBitmap(bitmap)
            memoryCache.put("custom_$targetId", displayBitmap)
            memoryCache.put(targetId, displayBitmap)
            displayBitmap
        } catch (e: Exception) {
            LogKeeper.writeLog(TAG, "Unable to snapshot installed app icon: ${e.message}")
            null
        }
    }

    fun evictIcon(context: Context, packageName: String) {
        memoryCache.remove(packageName)
        memoryCache.remove("custom_$packageName")
        val file = getIconFile(context, packageName)
        if (file.exists()) {
            file.delete()
        }
        val customFile = getCustomIconFile(context, packageName)
        if (customFile.exists()) {
            customFile.delete()
        }
    }

    /**
     * Invalidates in-memory icon bitmaps after backup restore replaces icon files.
     * Disk caches are left intact; subsequent lookups reload the updated file.
     */
    fun invalidateMemoryCache() {
        memoryCache.evictAll()
    }

    fun clearAll(context: Context) {
        memoryCache.evictAll()
        val dir = getCacheDir(context)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }
}
