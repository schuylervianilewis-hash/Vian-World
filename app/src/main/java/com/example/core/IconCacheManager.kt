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
        try {
            val safeName = "link_${uuid.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.webp"
            val file = File(getCacheDir(context), safeName)
            val density = context.resources.displayMetrics.density
            val targetPx = Math.round(TARGET_ICON_SIZE_DP * density).coerceIn(48, 144)
            val scaled = if (bitmap.width != targetPx || bitmap.height != targetPx) {
                Bitmap.createScaledBitmap(bitmap, targetPx, targetPx, true)
            } else {
                bitmap
            }
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.WEBP, 90, out)
            }
            val squircle = SquircleHelper.toSquircleBitmap(scaled)
            memoryCache.put("link:$uuid", squircle)
            return file.absolutePath
        } catch (e: Exception) {
            return null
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
        val squircle = SquircleHelper.toSquircleBitmap(bitmap)
        memoryCache.put("pwa:$pwaId", squircle)
    }

    fun evictPwaIcon(pwaId: String) {
        memoryCache.remove("pwa:$pwaId")
    }

    fun evictLinkIcon(uuid: String) {
        memoryCache.remove("link:$uuid")
    }

    fun deleteLinkIconFiles(context: Context, uuid: String) {
        val safe = uuid.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        getCacheDir(context).listFiles()?.filter {
            it.isFile && (it.name == "link_$safe.webp" || (it.name.startsWith("link_${safe}_site_") && it.name.endsWith(".webp")))
        }?.forEach { it.delete() }
        getCustomIconFile(context, "link:$uuid").delete()
        evictLinkIcon(uuid)
    }

    private fun decodeIconFile(file: File, targetPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val largestSide = maxOf(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (largestSide / sampleSize > targetPx * 2 && sampleSize < 65_536) sampleSize *= 2
        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        ) ?: return null
        try {
            val scale = minOf(targetPx.toFloat() / decoded.width, targetPx.toFloat() / decoded.height)
            val width = (decoded.width * scale).toInt().coerceAtLeast(1)
            val height = (decoded.height * scale).toInt().coerceAtLeast(1)
            val left = (targetPx - width) / 2f
            val top = (targetPx - height) / 2f
            val output = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
            Canvas(output).drawBitmap(decoded, null, RectF(left, top, left + width, top + height),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            return output
        } finally {
            decoded.recycle()
        }
    }

    fun getLinkIcon(context: Context, uuid: String, iconPath: String? = null): Bitmap? {
        val cacheKey = "link:$uuid"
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

    suspend fun saveCustomIconFromUri(context: Context, targetId: String, uri: android.net.Uri): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val contentResolver = context.contentResolver
            // Step 1: Query image dimensions without loading full bitmap into memory
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }

            val density = context.resources.displayMetrics.density
            val targetPx = Math.round(TARGET_ICON_SIZE_DP * density).coerceIn(48, 128)

            // Step 2: Compute inSampleSize
            var inSampleSize = 1
            if (options.outHeight > targetPx || options.outWidth > targetPx) {
                val halfHeight = options.outHeight / 2
                val halfWidth = options.outWidth / 2
                while ((halfHeight / inSampleSize) >= targetPx && (halfWidth / inSampleSize) >= targetPx) {
                    inSampleSize *= 2
                }
            }

            // Step 3: Decode downsampled bitmap
            val decodeOptions = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val sampledBmp = contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return@withContext null

            // Step 4: Scale to exact targetPx
            val finalBmp = if (sampledBmp.width != targetPx || sampledBmp.height != targetPx) {
                Bitmap.createScaledBitmap(sampledBmp, targetPx, targetPx, true)
            } else {
                sampledBmp
            }

            // Step 5: Save as compact WebP
            val file = getCustomIconFile(context, targetId)
            FileOutputStream(file).use { out ->
                finalBmp.compress(Bitmap.CompressFormat.WEBP, 85, out)
            }

            val squircle = SquircleHelper.toSquircleBitmap(finalBmp)
            memoryCache.put("custom_$targetId", squircle)
            memoryCache.put(targetId, squircle)
            return@withContext squircle
        } catch (e: Exception) {
            LogKeeper.writeLog(TAG, "Error saving custom icon: ${e.message}")
            return@withContext null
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
