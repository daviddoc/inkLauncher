package com.github.gezimos.inkos.data.weather

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset

internal object WeatherHttp {
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 14_000
    const val DEFAULT_USER_AGENT = "InkLauncher/1.0 (Android; https://github.com/gezimos/inkos)"

    fun get(
        urlString: String,
        headers: Map<String, String> = emptyMap(),
        charset: Charset = Charsets.UTF_8,
        userAgent: String = DEFAULT_USER_AGENT
    ): String {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("HTTP $status")
            }
            BufferedReader(InputStreamReader(connection.inputStream, charset)).use { reader ->
                return reader.readText()
            }
        } finally {
            connection.disconnect()
        }
    }

    fun JsonObject.optString(key: String): String? {
        val el = get(key) ?: return null
        return if (el.isJsonNull) null else runCatching { el.asString }.getOrNull()
    }

    fun JsonObject.optDouble(key: String): Double? {
        val el = get(key) ?: return null
        return if (el.isJsonNull) null else runCatching { el.asDouble }.getOrNull()
    }

    fun JsonObject.optInt(key: String): Int? {
        val el = get(key) ?: return null
        return if (el.isJsonNull) null else runCatching { el.asInt }.getOrNull()
    }

    fun JsonObject.optLong(key: String): Long? {
        val el = get(key) ?: return null
        return if (el.isJsonNull) null else runCatching { el.asLong }.getOrNull()
    }

    fun JsonArray.optString(index: Int): String? {
        if (index !in 0 until size()) return null
        val el = get(index)
        return if (el.isJsonNull) null else runCatching { el.asString }.getOrNull()
    }

    fun JsonArray.optDouble(index: Int): Double? {
        if (index !in 0 until size()) return null
        val el = get(index)
        return if (el.isJsonNull) null else runCatching { el.asDouble }.getOrNull()
    }

    fun JsonArray.optInt(index: Int): Int? {
        if (index !in 0 until size()) return null
        val el = get(index)
        return if (el.isJsonNull) null else runCatching { el.asInt }.getOrNull()
    }
}
