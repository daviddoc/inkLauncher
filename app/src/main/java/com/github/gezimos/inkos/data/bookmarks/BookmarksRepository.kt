package com.github.gezimos.inkos.data.bookmarks

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

class BookmarksRepository(private val appContext: Context) {

    private val cacheFile: File
        get() = File(appContext.filesDir, CACHE_FILE_NAME)

    suspend fun loadCached(): BookmarksDocument? = withContext(Dispatchers.IO) {
        val file = cacheFile
        if (!file.exists() || !file.isFile) return@withContext null
        try {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) return@withContext null
            DashboardBookmarksParser.parse(raw)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun syncFromUrl(url: String): BookmarksDocument = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        if (!DashboardBookmarksParser.isSafeWebUrl(trimmed)) {
            throw IllegalArgumentException("Invalid bookmarks URL")
        }
        val raw = downloadTextSafely(trimmed)
        val parsed = DashboardBookmarksParser.parse(raw)
            ?: throw IOException("No bookmarks found in remote document")
        writeCacheAtomically(raw)
        parsed
    }

    suspend fun importFromUri(uri: Uri): BookmarksDocument = withContext(Dispatchers.IO) {
        val input = appContext.contentResolver.openInputStream(uri)
            ?: throw IOException("Unable to open selected file")
        val raw = input.use { readBoundedUtf8(it) }
        val parsed = DashboardBookmarksParser.parse(raw)
            ?: throw IOException("No bookmarks found in selected file")
        writeCacheAtomically(raw)
        parsed
    }

    private fun downloadTextSafely(initialUrl: String): String {
        var currentUrl = initialUrl
        for (hop in 0..MAX_REDIRECTS) {
            if (!DashboardBookmarksParser.isSafeWebUrl(currentUrl)) {
                throw IOException("Blocked unsafe redirect URL")
            }
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "InkLauncher/1.0")
                setRequestProperty("Accept", "text/html,application/json,*/*")
            }
            try {
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IOException("Redirect missing Location header")
                    if (hop == MAX_REDIRECTS) {
                        throw IOException("Too many redirects")
                    }
                    currentUrl = URL(URL(currentUrl), location).toString()
                    continue
                }
                if (code !in 200..299) {
                    throw IOException("HTTP $code")
                }
                return connection.inputStream.use { readBoundedUtf8(it) }
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Too many redirects")
    }

    private fun readBoundedUtf8(stream: InputStream): String {
        val buffer = ByteArray(16 * 1024)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > MAX_DOWNLOAD_BYTES) {
                throw IOException("Bookmarks file exceeds 10 MB limit")
            }
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun writeCacheAtomically(raw: String) {
        val target = cacheFile
        val tmp = File(appContext.filesDir, "$CACHE_FILE_NAME.tmp")
        tmp.writeText(raw, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(raw, Charsets.UTF_8)
            tmp.delete()
        }
    }

    companion object {
        private const val CACHE_FILE_NAME = "bookmarks_cache.dat"
        private const val MAX_DOWNLOAD_BYTES = 10 * 1024 * 1024
        private const val CONNECT_TIMEOUT_MS = 12_000
        private const val READ_TIMEOUT_MS = 12_000
        private const val MAX_REDIRECTS = 5
    }
}
