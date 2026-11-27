package com.github.gezimos.inkos.data

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PrefsBackupSecurityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `backup export strips device-specific calendar identifiers`() {
        val raw = mapOf(
            Constants.PrefKeys.EVENTS_CALENDAR_ID to 123L,
            Constants.PrefKeys.EVENTS_CALENDAR_NAME to "Personal",
            Constants.PrefKeys.WIDGET_SWIPE_THRESHOLD to 96
        )

        val cleaned = BackupSanitizer.stripDeviceSpecificKeys(raw)
        assertFalse(cleaned.containsKey(Constants.PrefKeys.EVENTS_CALENDAR_ID))
        assertFalse(cleaned.containsKey(Constants.PrefKeys.EVENTS_CALENDAR_NAME))
        assertEquals(96, cleaned[Constants.PrefKeys.WIDGET_SWIPE_THRESHOLD])
    }

    @Test
    fun `path confinement blocks traversal, outside directories, and missing files`() {
        val filesDir = tempFolder.newFolder("app_files")
        val outsideFile = tempFolder.newFile("secret.txt").apply { writeText("secret") }
        val insideFile = File(filesDir, "wallpaper.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val siblingPrefixDir = tempFolder.newFolder("app_files_evil")
        val siblingFile = File(siblingPrefixDir, "evil.png").apply { writeBytes(byteArrayOf(9)) }

        assertEquals(insideFile.absolutePath, BackupSanitizer.sanitizeWallpaperPath(filesDir, insideFile.absolutePath))
        assertNull(BackupSanitizer.sanitizeWallpaperPath(filesDir, outsideFile.absolutePath))
        assertNull(BackupSanitizer.sanitizeWallpaperPath(filesDir, "${filesDir.absolutePath}/../secret.txt"))
        assertNull(BackupSanitizer.sanitizeWallpaperPath(filesDir, siblingFile.absolutePath))
        assertNull(BackupSanitizer.sanitizeWallpaperPath(filesDir, File(filesDir, "missing.png").absolutePath))
        assertNull(BackupSanitizer.sanitizeWallpaperPath(filesDir, ""))
    }

    @Test
    fun `font path sanitization retains only valid internal files`() {
        val filesDir = tempFolder.newFolder("fonts_root")
        val validFont = File(filesDir, "custom.ttf").apply { writeBytes(byteArrayOf(4, 5, 6)) }
        val outsideFont = tempFolder.newFile("outside.ttf").apply { writeBytes(byteArrayOf(7, 8, 9)) }

        val sanitized = BackupSanitizer.sanitizeFontPaths(
            baseDir = filesDir,
            paths = listOf(validFont.absolutePath, outsideFont.absolutePath, "/etc/passwd")
        )
        assertEquals(setOf(validFont.absolutePath), sanitized)
    }

    @Test
    fun `home widgets backup sanitization resets stale widget ids and blocks unsafe icon paths`() {
        val filesDir = tempFolder.newFolder("widgets_files")
        val validIcon = File(filesDir, "icon.png").apply { writeBytes(byteArrayOf(1, 2)) }
        val outsideIcon = tempFolder.newFile("outside_icon.png").apply { writeBytes(byteArrayOf(3, 4)) }

        val widgets = listOf(
            HomeWidgetEntry(
                id = "w-valid-android",
                kind = HomeWidgetKind.ANDROID_WIDGET,
                androidWidgetId = 10
            ),
            HomeWidgetEntry(
                id = "w-stale-android",
                kind = HomeWidgetKind.ANDROID_WIDGET,
                androidWidgetId = 999
            ),
            HomeWidgetEntry(
                id = "w-space",
                kind = HomeWidgetKind.SHORTCUT_SPACE,
                shortcutSpace = ShortcutSpaceConfig(
                    title = "Shortcuts",
                    items = listOf(
                        ShortcutSpaceItem(
                            id = "safe",
                            label = "Safe",
                            customImagePath = validIcon.absolutePath
                        ),
                        ShortcutSpaceItem(
                            id = "traversal",
                            label = "Traversal",
                            customImagePath = "${filesDir.absolutePath}/../outside_icon.png"
                        ),
                        ShortcutSpaceItem(
                            id = "outside",
                            label = "Outside",
                            customImagePath = outsideIcon.absolutePath
                        )
                    )
                )
            )
        )

        val sanitizedJson = BackupSanitizer.sanitizeHomeWidgetsJson(
            json = HomeWidgetSerializer.toJson(widgets),
            baseDir = filesDir,
            isValidWidgetId = { it == 10 }
        )

        assertNotNull(sanitizedJson)
        val restored = HomeWidgetSerializer.fromJson(sanitizedJson)!!
        assertEquals(3, restored.size)
        assertEquals(10, restored[0].androidWidgetId)
        assertEquals(-1, restored[1].androidWidgetId)

        val restoredItems = restored[2].shortcutSpace!!.items
        assertEquals(validIcon.absolutePath, restoredItems[0].customImagePath)
        assertEquals("", restoredItems[1].customImagePath)
        assertEquals("", restoredItems[2].customImagePath)
    }

    @Test
    fun `spanish localization strings XML is well-formed and covers default keys`() {
        val defaultStrings = File("src/main/res/values/strings.xml")
        val spanishStrings = File("src/main/res/values-es/strings.xml")
        assertTrue("Default strings.xml should exist", defaultStrings.isFile)
        assertTrue("Spanish strings.xml should exist", spanishStrings.isFile)

        fun parseKeys(file: File): Map<String, String> {
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val nodes = doc.getElementsByTagName("string")
            val result = LinkedHashMap<String, String>()
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                val name = node.attributes?.getNamedItem("name")?.nodeValue ?: continue
                result[name] = node.textContent
            }
            return result
        }

        val defaultMap = parseKeys(defaultStrings)
        val spanishMap = parseKeys(spanishStrings)

        val missingInSpanish = defaultMap.keys - spanishMap.keys
        assertTrue("Missing Spanish keys: $missingInSpanish", missingInSpanish.isEmpty())
        assertEquals("Ajustes", spanishMap["settings_name"])
        assertEquals("Widgets de inicio", spanishMap["home_widgets_title"])
        assertEquals("Modo infinito", spanishMap["home_widgets_infinite_scroll"])
    }

    @Test
    fun `backup export strips weather sync timestamp while preserving weather, bookmarks, and sync config`() {
        val raw = mapOf(
            Constants.PrefKeys.WEATHER_LAST_SYNC_AT to 1700000000000L,
            Constants.PrefKeys.WEATHER_CITIES_JSON to """[{"id":"madrid","name":"Madrid","latitude":40.4168,"longitude":-3.7038}]""",
            Constants.PrefKeys.WEATHER_PROVIDER to "MET_NORWAY",
            Constants.PrefKeys.BOOKMARKS_URL to "https://example.com/bookmarks.html",
            Constants.PrefKeys.SHOW_DATE_WEATHER to true,
            Constants.PrefKeys.APP_DRAWER_SEARCH_BOOKMARKS to false,
            Constants.PrefKeys.BACKGROUND_SYNC_ENABLED to true,
            Constants.PrefKeys.BACKGROUND_SYNC_INTERVAL_MINUTES to 180,
            Constants.PrefKeys.BACKGROUND_SYNC_WIFI_ONLY to true
        )

        val cleaned = BackupSanitizer.stripDeviceSpecificKeys(raw)
        assertFalse(cleaned.containsKey(Constants.PrefKeys.WEATHER_LAST_SYNC_AT))
        assertEquals(raw[Constants.PrefKeys.WEATHER_CITIES_JSON], cleaned[Constants.PrefKeys.WEATHER_CITIES_JSON])
        assertEquals("MET_NORWAY", cleaned[Constants.PrefKeys.WEATHER_PROVIDER])
        assertEquals("https://example.com/bookmarks.html", cleaned[Constants.PrefKeys.BOOKMARKS_URL])
        assertEquals(true, cleaned[Constants.PrefKeys.SHOW_DATE_WEATHER])
        assertEquals(false, cleaned[Constants.PrefKeys.APP_DRAWER_SEARCH_BOOKMARKS])
        assertEquals(true, cleaned[Constants.PrefKeys.BACKGROUND_SYNC_ENABLED])
        assertEquals(180, cleaned[Constants.PrefKeys.BACKGROUND_SYNC_INTERVAL_MINUTES])
        assertEquals(true, cleaned[Constants.PrefKeys.BACKGROUND_SYNC_WIFI_ONLY])
    }

    @Test
    fun `weather provider and cities JSON sanitization drops malformed, out-of-range, and duplicate entries`() {
        assertEquals("OPEN_METEO", BackupSanitizer.sanitizeWeatherProvider(null))
        assertEquals("OPEN_METEO", BackupSanitizer.sanitizeWeatherProvider("unknown_provider"))
        assertEquals("AEMET", BackupSanitizer.sanitizeWeatherProvider("aemet"))

        val rawCities = """
            [
              {"id":"mad","name":" Madrid ","admin1":" Madrid ","country":"Spain","countryCode":"ES","latitude":40.4168,"longitude":-3.7038,"timezone":""},
              {"id":"mad","name":"Duplicate Madrid","latitude":40.4,"longitude":-3.7},
              {"id":"","name":"Missing Id","latitude":40.0,"longitude":-3.0},
              {"id":"bad-lat","name":"Pole Out","latitude":120.0,"longitude":10.0},
              {"id":"bad-lon","name":"Lon Out","latitude":10.0,"longitude":-210.0},
              {"id":"bcn","name":"Barcelona","latitude":41.3874,"longitude":2.1686,"timezone":"Europe/Madrid"}
            ]
        """.trimIndent()

        val cleanedJson = BackupSanitizer.sanitizeWeatherCitiesJson(rawCities)
        assertNotNull(cleanedJson)
        assertTrue(cleanedJson!!.contains("Madrid"))
        assertTrue(cleanedJson.contains("Barcelona"))
        assertTrue(cleanedJson.contains("\"timezone\":\"auto\""))
        assertFalse(cleanedJson.contains("Duplicate Madrid"))
        assertFalse(cleanedJson.contains("Missing Id"))
        assertFalse(cleanedJson.contains("bad-lat"))
        assertFalse(cleanedJson.contains("bad-lon"))

        assertEquals("", BackupSanitizer.sanitizeWeatherCitiesJson("   "))
        assertNull(BackupSanitizer.sanitizeWeatherCitiesJson("{not-an-array"))
    }
}

