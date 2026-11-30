package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

/** Public-page favicon discovery. Only site-owned icons are persisted; provider placeholders are not. */
object FaviconFetcher {
    private const val TAG = "FaviconFetcher"
    private const val TIMEOUT_MS = 4_000
    private const val MAX_HTML_BYTES = 512 * 1024
    private const val MAX_ICON_BYTES = 2 * 1024 * 1024
    private const val MAX_CANDIDATES = 12
    private const val MAX_DECODE_SIDE = 512
    private const val TARGET_ICON_SIZE_DP = 56
    private data class PageResponse(val finalUrl: String, val html: String)

    suspend fun fetchAndCacheSiteIcon(
        context: Context,
        uuid: String,
        siteUrl: String,
        forceNewFile: Boolean = false
    ): String? = withContext(Dispatchers.IO) {
            val pageUrl = normalizePageUrl(siteUrl) ?: return@withContext null
            val page = downloadPage(pageUrl)
            val baseUrl = page?.finalUrl ?: pageUrl
            val candidates = linkedSetOf<String>()
            if (page != null) candidates.addAll(parseIconCandidates(page.html, baseUrl))
            val origin = runCatching {
                val uri = URI(baseUrl)
                URI(uri.scheme, uri.authority, "/", null, null).toString()
            }.getOrNull()
            if (origin != null) candidates.addAll(listOf(
                URI(origin).resolve("/favicon.ico").toString(),
                URI(origin).resolve("/favicon.png").toString(),
                URI(origin).resolve("/apple-touch-icon.png").toString(),
                URI(origin).resolve("/apple-touch-icon-precomposed.png").toString()
            ))

            val targetPx = Math.round(TARGET_ICON_SIZE_DP * context.resources.displayMetrics.density).coerceIn(48, 144)
            val safeUuid = uuid.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val hash = MessageDigest.getInstance("SHA-256").digest(pageUrl.toByteArray(Charsets.UTF_8))
                .take(6).joinToString("") { "%02x".format(it) }
            val refreshSuffix = if (forceNewFile) "_${System.nanoTime()}" else ""
            val output = File(
                IconCacheManager.getCacheDir(context),
                "link_${safeUuid}_site_${hash}${refreshSuffix}.webp"
            )
            val temp = File.createTempFile("favicon_${safeUuid}_", ".tmp", output.parentFile)

            for (candidate in candidates.take(MAX_CANDIDATES)) {
                val raw = downloadIcon(candidate) ?: continue
                val fitted = fitInsideSquare(raw, targetPx)
                if (fitted !== raw) raw.recycle()
                try {
                    val saved = FileOutputStream(temp).use { fitted.compress(Bitmap.CompressFormat.WEBP, 90, it) }
                    if (!saved) {
                        temp.delete()
                        continue
                    }
                    if (output.exists()) output.delete()
                    if (!temp.renameTo(output)) {
                        temp.copyTo(output, overwrite = true)
                        temp.delete()
                    }
                    IconCacheManager.evictLinkIcon(uuid)
                    LogKeeper.writeLog(TAG, "Cached site favicon from host ${runCatching { URI(candidate).host }.getOrNull()}")
                    return@withContext output.absolutePath
                } catch (e: Exception) {
                    LogKeeper.writeLog(TAG, "Favicon save failed: ${e.message}")
                    temp.delete()
                } finally {
                    if (!fitted.isRecycled) fitted.recycle()
                }
            }
            null
        }

    internal fun parseIconCandidates(html: String, pageUrl: String): List<String> {
        val base = runCatching { URI(pageUrl) }.getOrNull() ?: return emptyList()
        val results = linkedSetOf<String>()
        val tags = Regex("""(?is)<link\b[^>]*>""")
        val attrs = Regex("""([a-zA-Z_:][a-zA-Z0-9_:.-]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""")
        for (tag in tags.findAll(html)) {
            val values = mutableMapOf<String, String>()
            for (match in attrs.findAll(tag.value)) {
                val key = match.groupValues[1].lowercase(Locale.ROOT)
                val value = match.groupValues[2].ifEmpty { match.groupValues[3].ifEmpty { match.groupValues[4] } }
                values[key] = value.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
            }
            val rel = values["rel"]?.lowercase(Locale.ROOT)?.split(Regex("\\s+")).orEmpty()
            if (rel.none { it == "icon" || it == "apple-touch-icon" || it == "apple-touch-icon-precomposed" }) continue
            val href = values["href"]?.trim().orEmpty()
            if (href.isEmpty()) continue
            val resolved = runCatching { base.resolve(URI(href)).normalize() }.getOrNull() ?: continue
            if (resolved.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https") || resolved.host.isNullOrBlank()) continue
            results.add(resolved.toASCIIString())
            if (results.size >= MAX_CANDIDATES) break
        }
        return results.toList()
    }

    private fun normalizePageUrl(raw: String): String? {
        val normalized = if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) raw else "https://$raw"
        val uri = runCatching { URI(normalized).normalize() }.getOrNull() ?: return null
        if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https") || uri.host.isNullOrBlank()) return null
        return uri.toASCIIString()
    }

    private fun downloadPage(url: String): PageResponse? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
                setRequestProperty("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5")
            }
            if (connection.responseCode !in 200..299) return null
            val type = connection.contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
            if (type != null && type !in setOf("text/html", "application/xhtml+xml")) return null
            val bytes = readBounded(connection.inputStream, MAX_HTML_BYTES) ?: return null
            val finalUrl = connection.url?.toString()?.takeIf { normalizePageUrl(it) != null } ?: url
            PageResponse(finalUrl, bytes.toString(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun downloadIcon(url: String): Bitmap? {
        var connection: HttpURLConnection? = null
        return try {
            val uri = URI(url)
            if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https") || uri.host.isNullOrBlank()) return null
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
                setRequestProperty("Accept", "image/avif,image/webp,image/png,image/*,*/*;q=0.8")
            }
            if (connection.responseCode !in 200..299 || connection.contentLength > MAX_ICON_BYTES) return null
            val type = connection.contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
            if (type != null && !type.startsWith("image/") && type != "application/octet-stream") return null
            decodeSampled(readBounded(connection.inputStream, MAX_ICON_BYTES) ?: return null)
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun readBounded(input: java.io.InputStream, maxBytes: Int): ByteArray? {
        input.use { stream ->
            val output = ByteArrayOutputStream(minOf(maxBytes, 16 * 1024))
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                total += count
                if (total > maxBytes) return null
                output.write(buffer, 0, count)
            }
            return output.toByteArray()
        }
    }

    private fun decodeSampled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val largest = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (largest / sample > MAX_DECODE_SIDE && sample < 65_536) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        })
    }

    private fun fitInsideSquare(source: Bitmap, size: Int): Bitmap {
        val scale = minOf(size.toFloat() / source.width, size.toFloat() / source.height)
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        val left = (size - width) / 2f
        val top = (size - height) / 2f
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { output ->
            Canvas(output).drawBitmap(source, null, RectF(left, top, left + width, top + height),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
    }
}
