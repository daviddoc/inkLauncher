package com.github.gezimos.inkos.helper

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.github.gezimos.inkos.R
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.UUID

data class WebSearchEngine(
    val id: String,
    val name: String,
    val urlTemplate: String,
    val enabled: Boolean = true,
    val isCustom: Boolean = false
)

object WebSearchHelper {

    private val gson = Gson()

    val DEFAULT_ENGINES: List<WebSearchEngine> = listOf(
        WebSearchEngine(
            id = "ecosia",
            name = "Ecosia",
            urlTemplate = "https://www.ecosia.org/search?q=%s",
            enabled = true,
            isCustom = false
        ),
        WebSearchEngine(
            id = "qwant",
            name = "Qwant",
            urlTemplate = "https://www.qwant.com/?q=%s",
            enabled = true,
            isCustom = false
        ),
        WebSearchEngine(
            id = "reddit",
            name = "Reddit",
            urlTemplate = "https://www.reddit.com/search/?q=%s",
            enabled = true,
            isCustom = false
        ),
        WebSearchEngine(
            id = "youtube",
            name = "YouTube",
            urlTemplate = "https://www.youtube.com/results?search_query=%s",
            enabled = true,
            isCustom = false
        )
    )

    fun parseEngines(json: String?): List<WebSearchEngine> {
        if (json.isNullOrBlank()) return DEFAULT_ENGINES
        return try {
            val type = object : TypeToken<List<WebSearchEngine>>() {}.type
            val parsed: List<WebSearchEngine>? = gson.fromJson(json, type)
            if (parsed.isNullOrEmpty()) DEFAULT_ENGINES else parsed
        } catch (_: Exception) {
            DEFAULT_ENGINES
        }
    }

    fun serializeEngines(engines: List<WebSearchEngine>): String {
        return gson.toJson(engines)
    }

    fun createCustomEngine(name: String, rawUrl: String): WebSearchEngine? {
        val cleanName = name.trim()
        var cleanUrl = rawUrl.trim()
        if (cleanName.isEmpty() || cleanUrl.isEmpty()) return null
        if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
            !cleanUrl.startsWith("https://", ignoreCase = true)
        ) {
            cleanUrl = "https://$cleanUrl"
        }
        val parsedUri = try {
            Uri.parse(cleanUrl.replace("%s", "test"))
        } catch (_: Exception) {
            null
        }
        if (parsedUri?.host.isNullOrBlank()) return null

        return WebSearchEngine(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            urlTemplate = cleanUrl,
            enabled = true,
            isCustom = true
        )
    }

    fun buildSearchUrl(engine: WebSearchEngine, query: String): String {
        val encoded = Uri.encode(query.trim())
        return if (engine.urlTemplate.contains("%s")) {
            engine.urlTemplate.replace("%s", encoded)
        } else {
            engine.urlTemplate + encoded
        }
    }

    fun launchEngineSearch(context: Context, engine: WebSearchEngine, query: String) {
        val url = buildSearchUrl(engine, query)
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, context.getString(R.string.search_no_browser), Toast.LENGTH_SHORT).show()
        }
    }
}
