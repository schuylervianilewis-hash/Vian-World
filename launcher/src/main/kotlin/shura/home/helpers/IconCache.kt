package shura.home.helpers

import android.content.Context
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.os.UserManager
import androidx.core.graphics.drawable.toBitmap
import shura.home.models.AppLauncher
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

internal object SystemIconCacheIdentity {
    private const val SCHEMA = 1

    fun buildFileName(
        packageName: String,
        activityName: String,
        userSerial: Long,
        versionCode: Long,
        lastUpdateTime: Long,
        densityDpi: Int
    ): String {
        val safePackage = packageName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val identity = listOf(
            SCHEMA.toString(),
            activityName,
            userSerial.toString(),
            versionCode.toString(),
            lastUpdateTime.toString(),
            densityDpi.toString()
        ).joinToString("|")
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(identity.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return safePackage + "-" + digest + ".webp"
    }
}

object IconCache {
    private const val SYSTEM_CACHE_DIRECTORY = "launcher_system_icons_v1"
    private const val SYSTEM_CACHE_MAX_BYTES = 64L * 1024L * 1024L
    private const val SYSTEM_ICON_SIZE_DP = 96

    private val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024).toInt()
    private val cacheSizeKb = (maxMemoryKb / 16).coerceIn(8 * 1024, 24 * 1024)
    private val identityCache = ConcurrentHashMap<String, SystemIconIdentity>()
    private val packageIconKeyCache = ConcurrentHashMap<String, String>()
    private val diskCacheLock = Any()

    private val drawableCache = object : androidx.collection.LruCache<String, Drawable>(cacheSizeKb) {
        override fun sizeOf(key: String, value: Drawable): Int = when (value) {
            is BitmapDrawable -> (value.bitmap.byteCount / 1024).coerceAtLeast(1)
            else -> 128
        }
    }

    @Volatile private var cachedLaunchers = emptyList<AppLauncher>()
    var launchers: List<AppLauncher>
        get() = cachedLaunchers
        set(value) { synchronized(this) { cachedLaunchers = value } }

    fun getDrawable(key: String): Drawable? = synchronized(drawableCache) { drawableCache.get(key) }
    fun putDrawable(key: String, drawable: Drawable) = synchronized(drawableCache) { drawableCache.put(key, drawable) }
    fun removeDrawable(key: String) = synchronized(drawableCache) { drawableCache.remove(key) }

    /** Loads an undecorated system icon from disk before calling PackageManager. */
    fun getOrLoadSystemIcon(
        context: Context,
        packageName: String,
        activityName: String?,
        loader: () -> Drawable?
    ): Drawable? {
        val requestKey = packageName + "|" + activityName.orEmpty()
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            return packageIconKeyCache[requestKey]?.let { getDrawable(it) }
        }

        val identity = resolveSystemIconIdentity(context, packageName) ?: return loader()
        val fileName = buildSystemIconFileName(
            packageName,
            activityName.orEmpty(),
            identity.userSerial,
            identity.versionCode,
            identity.lastUpdateTime,
            identity.densityDpi
        )
        val memoryKey = "system:" + fileName
        if (packageIconKeyCache.size > 1024) packageIconKeyCache.clear()
        packageIconKeyCache[requestKey] = memoryKey
        getDrawable(memoryKey)?.let { return it }

        val file = File(getSystemIconCacheDirectory(context), fileName)
        if (file.isFile && file.length() > 0L) {
            val decoded = try { BitmapFactory.decodeFile(file.absolutePath) } catch (_: Exception) { null }
            if (decoded != null && !decoded.isRecycled) {
                val drawable = BitmapDrawable(context.resources, decoded)
                putDrawable(memoryKey, drawable)
                file.setLastModified(System.currentTimeMillis())
                return drawable
            }
            file.delete()
        }

        val rawDrawable = try { loader() } catch (_: Exception) { null } ?: return null
        val targetPx = (SYSTEM_ICON_SIZE_DP * context.resources.displayMetrics.density).toInt().coerceIn(96, 288)
        val bitmap = try {
            rawDrawable.toBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
        } catch (_: Exception) {
            return rawDrawable
        }
        if (bitmap.width <= 0 || bitmap.height <= 0) return rawDrawable
        val cacheBitmap = if (bitmap.width == targetPx && bitmap.height == targetPx) bitmap else try {
            Bitmap.createScaledBitmap(bitmap, targetPx, targetPx, true)
        } catch (_: Exception) {
            return rawDrawable
        }

        try {
            synchronized(diskCacheLock) {
                writeAtomically(file, cacheBitmap)
                trimDiskCache(file.parentFile)
            }
        } catch (_: Exception) {
            // Cache failures must not prevent the system icon from being shown.
        }
        return BitmapDrawable(context.resources, cacheBitmap).also { putDrawable(memoryKey, it) }
    }

    internal data class SystemIconIdentity(
        val userSerial: Long,
        val versionCode: Long,
        val lastUpdateTime: Long,
        val densityDpi: Int
    )

    internal fun buildSystemIconFileName(
        packageName: String,
        activityName: String,
        userSerial: Long,
        versionCode: Long,
        lastUpdateTime: Long,
        densityDpi: Int
    ): String = SystemIconCacheIdentity.buildFileName(
        packageName, activityName, userSerial, versionCode, lastUpdateTime, densityDpi
    )

    private fun resolveSystemIconIdentity(context: Context, packageName: String): SystemIconIdentity? {
        return try {
            val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
            val userSerial = userManager?.getSerialNumberForUser(Process.myUserHandle())
                ?: Process.myUid().toLong()
            val densityDpi = context.resources.displayMetrics.densityDpi
            val cacheKey = packageName + "|" + userSerial + "|" + densityDpi
            identityCache[cacheKey]?.let { return it }

            val packageFlags: Int = if (Build.VERSION.SDK_INT >= 35) {
                android.content.pm.PackageManager.MATCH_ARCHIVED_PACKAGES.toInt()
            } else {
                0
            }
            val packageInfo: PackageInfo = if (Build.VERSION.SDK_INT >= 33) {
                context.packageManager.getPackageInfo(
                    packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(packageFlags.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, packageFlags)
            }
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode.toLong()
            }
            SystemIconIdentity(userSerial, versionCode, packageInfo.lastUpdateTime, densityDpi)
                .also {
                    if (identityCache.size > 512) identityCache.clear()
                    identityCache[cacheKey] = it
                }
        } catch (_: Exception) {
            null
        }
    }

    private fun getSystemIconCacheDirectory(context: Context): File =
        File(context.noBackupFilesDir, SYSTEM_CACHE_DIRECTORY).apply { if (!exists()) mkdirs() }

    private fun writeAtomically(file: File, bitmap: Bitmap) {
        val directory = file.parentFile ?: return
        if (!directory.exists() && !directory.mkdirs()) return
        val temporary = File(directory, file.name + ".tmp")
        try {
            FileOutputStream(temporary).use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.WEBP, 88, output)) {
                    throw IllegalStateException("Unable to encode cached system icon")
                }
                output.fd.sync()
            }
            try {
                // POSIX rename within the same private cache directory atomically replaces
                // the previous entry, so readers never observe a partially written icon.
                android.system.Os.rename(temporary.absolutePath, file.absolutePath)
            } catch (renameError: Exception) {
                if (file.exists() && !file.delete()) throw renameError
                if (!temporary.renameTo(file)) throw renameError
            }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    private fun trimDiskCache(directory: File?) {
        directory ?: return
        directory.listFiles()?.filter { it.isFile && it.name.endsWith(".tmp") }?.forEach { it.delete() }
        val files = directory.listFiles()?.filter { it.isFile && it.extension == "webp" } ?: return
        var totalBytes = files.sumOf { it.length() }
        if (totalBytes <= SYSTEM_CACHE_MAX_BYTES) return
        files.sortedBy { it.lastModified() }.forEach { file ->
            if (totalBytes <= SYSTEM_CACHE_MAX_BYTES) return
            val length = file.length()
            if (file.delete()) totalBytes -= length
        }
    }

    /** Removes one package's system icons. User custom icons are stored elsewhere and untouched. */
    fun invalidatePackage(context: Context, packageName: String) {
        val safePackage = packageName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        synchronized(diskCacheLock) {
            getSystemIconCacheDirectory(context).listFiles()?.filter {
                it.isFile && it.name.startsWith(safePackage + "-") && it.extension == "webp"
            }?.forEach { it.delete() }
        }
        identityCache.keys.filter { it.startsWith(packageName + "|") }.forEach { identityCache.remove(it) }
        packageIconKeyCache.keys.filter { it.startsWith(packageName + "|") }.forEach { packageIconKeyCache.remove(it) }
        synchronized(drawableCache) {
            drawableCache.snapshot().keys.filter { it.startsWith("system:" + safePackage + "-") }
                .forEach { drawableCache.remove(it) }
        }
        launchers.filter { it.packageName == packageName }.forEach { launcher ->
            launcher.drawable = null
            val identifier = launcher.getLauncherIdentifier()
            removeDrawable(identifier)
            removeDrawable(identifier + "_archived")
            removeDrawable(identifier + "_locked")
            removeDrawable(identifier + "_archived_locked")
        }
    }

    fun clearDrawables() {
        launchers.forEach { it.drawable = null }
        synchronized(drawableCache) { drawableCache.evictAll() }
    }

    fun clear() {
        clearDrawables()
        launchers = emptyList()
    }
}
