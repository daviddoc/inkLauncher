package com.github.gezimos.inkos.data

import com.github.gezimos.inkos.data.bookmarks.DashboardBookmarksParser
import com.github.gezimos.inkos.data.weather.SavedCity
import com.github.gezimos.inkos.data.weather.WeatherProvider
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

/**
 * Pure, framework-independent backup export/import sanitization helpers
 * used by [Prefs] to keep imported file paths inside the app sandbox and
 * clear stale device-specific identifiers.
 */
object BackupSanitizer {

    private val gson = Gson()

    fun stripDeviceSpecificKeys(entries: Map<String, Any?>): HashMap<String, Any?> {
        val result = HashMap(entries)
        result.remove(Constants.PrefKeys.EVENTS_CALENDAR_ID)
        result.remove(Constants.PrefKeys.EVENTS_CALENDAR_NAME)
        result.remove(Constants.PrefKeys.BOOKMARKS_LAST_SYNC_AT)
        result.remove(Constants.PrefKeys.BOOKMARKS_SAVED_AT)
        result.remove(Constants.PrefKeys.WEATHER_LAST_SYNC_AT)
        return result
    }

    fun sanitizeWebUrl(url: String?): String? {
        val trimmed = url?.trim().orEmpty()
        return if (DashboardBookmarksParser.isSafeWebUrl(trimmed)) trimmed else null
    }

    fun sanitizeWeatherProvider(raw: String?): String {
        return WeatherProvider.fromStored(raw).name
    }

    private data class RawSavedCity(
        val id: String? = null,
        val name: String? = null,
        val admin1: String? = null,
        val country: String? = null,
        val countryCode: String? = null,
        val latitude: Double? = null,
        val longitude: Double? = null,
        val timezone: String? = null
    )

    fun sanitizeWeatherCitiesJson(raw: String?): String? {
        if (raw.isNullOrBlank()) return ""
        return try {
            val type = object : TypeToken<List<RawSavedCity?>>() {}.type
            val parsed = gson.fromJson<List<RawSavedCity?>>(raw, type).orEmpty()
            val seenIds = HashSet<String>()
            val cleaned = parsed.mapNotNull { city ->
                if (city == null) return@mapNotNull null
                val id = city.id.orEmpty().trim()
                val name = city.name.orEmpty().trim()
                val lat = city.latitude ?: return@mapNotNull null
                val lon = city.longitude ?: return@mapNotNull null
                val validCoords = lat.isFinite() && lon.isFinite() &&
                    lat in -90.0..90.0 && lon in -180.0..180.0
                if (id.isEmpty() || name.isEmpty() || !validCoords || !seenIds.add(id)) {
                    null
                } else {
                    SavedCity(
                        id = id,
                        name = name,
                        admin1 = city.admin1.orEmpty().trim(),
                        country = city.country.orEmpty().trim(),
                        countryCode = city.countryCode.orEmpty().trim(),
                        latitude = lat,
                        longitude = lon,
                        timezone = city.timezone.orEmpty().trim().ifEmpty { "auto" }
                    )
                }
            }
            gson.toJson(cleaned)
        } catch (_: Exception) {
            null
        }
    }

    fun isSafeInternalFilePath(baseDir: File, path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return try {
            val canonicalBase = baseDir.canonicalPath
            val target = File(path).canonicalFile
            val targetPath = target.path
            (targetPath == canonicalBase || targetPath.startsWith(canonicalBase + File.separator)) &&
                target.isFile
        } catch (_: Exception) {
            false
        }
    }

    fun sanitizeWallpaperPath(baseDir: File, path: String?): String? {
        return if (isSafeInternalFilePath(baseDir, path)) path else null
    }

    fun sanitizeFontPaths(baseDir: File, paths: Collection<String>): MutableSet<String> {
        return paths.filter { isSafeInternalFilePath(baseDir, it) }.toMutableSet()
    }

    fun sanitizeHomeWidgetsJson(
        json: String,
        baseDir: File,
        isValidWidgetId: (Int) -> Boolean
    ): String? {
        val parsed = HomeWidgetSerializer.fromJson(json) ?: return null
        val sanitized = parsed.map { entry ->
            var updated = entry
            if (updated.kind == HomeWidgetKind.ANDROID_WIDGET &&
                updated.androidWidgetId != -1 &&
                !isValidWidgetId(updated.androidWidgetId)
            ) {
                updated = updated.copy(androidWidgetId = -1)
            }
            val space = updated.shortcutSpace
            if (space != null) {
                val sanitizedItems = space.items.map { item ->
                    if (item.customImagePath.isNotBlank() &&
                        !isSafeInternalFilePath(baseDir, item.customImagePath)
                    ) {
                        item.copy(customImagePath = "")
                    } else {
                        item
                    }
                }
                updated = updated.copy(shortcutSpace = space.copy(items = sanitizedItems))
            }
            updated
        }
        return HomeWidgetSerializer.toJson(sanitized)
    }
}
