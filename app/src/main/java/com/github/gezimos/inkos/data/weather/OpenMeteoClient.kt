package com.github.gezimos.inkos.data.weather

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Open-Meteo client & pure JSON parser mirroring Breezy Weather's default FOSS weather source.
 * Uses free, keyless Open-Meteo endpoints for geocoding, forecast, and air quality.
 */
object OpenMeteoClient {

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 12_000
    private const val USER_AGENT = "InkLauncher-Weather/1.0 (Open-Meteo)"

    fun searchCities(query: String, language: String = Locale.getDefault().language): List<SavedCity> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val lang = language.take(2).ifBlank { "en" }
        val url = "https://geocoding-api.open-meteo.com/v1/search" +
            "?name=$encoded&count=10&language=$lang&format=json"
        val body = httpGet(url)
        return parseGeocodingResponse(body)
    }

    fun fetchWeatherSnapshot(city: SavedCity, includeAirQuality: Boolean = true): WeatherSnapshot {
        val lat = String.format(Locale.US, "%.4f", city.latitude)
        val lon = String.format(Locale.US, "%.4f", city.longitude)

        val forecastUrl = buildString {
            append("https://api.open-meteo.com/v1/forecast")
            append("?latitude=").append(lat)
            append("&longitude=").append(lon)
            append("&timezone=auto")
            append("&forecast_days=10")
            append("&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code,cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m")
            append("&hourly=temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,precipitation_probability,precipitation,weather_code,visibility,wind_speed_10m,wind_direction_10m,uv_index,is_day")
            append("&daily=weather_code,temperature_2m_max,temperature_2m_min,apparent_temperature_max,apparent_temperature_min,sunrise,sunset,uv_index_max,precipitation_sum,precipitation_probability_max,wind_speed_10m_max,wind_direction_10m_dominant")
        }

        val forecastBody = httpGet(forecastUrl)
        val airQuality = if (includeAirQuality) fetchAirQualityOnly(city) else null

        return parseForecastResponse(
            city = city,
            json = forecastBody,
            airQuality = airQuality,
            fetchedAtMillis = System.currentTimeMillis()
        )
    }

    fun fetchAirQualityOnly(city: SavedCity): AirQualitySnapshot? {
        return try {
            val lat = String.format(Locale.US, "%.4f", city.latitude)
            val lon = String.format(Locale.US, "%.4f", city.longitude)
            val aqiUrl = "https://air-quality-api.open-meteo.com/v1/air-quality" +
                "?latitude=$lat&longitude=$lon" +
                "&current=european_aqi,us_aqi,pm10,pm2_5,carbon_monoxide,nitrogen_dioxide,sulphur_dioxide,ozone"
            parseAirQualityResponse(httpGet(aqiUrl))
        } catch (_: Exception) {
            null
        }
    }

    fun parseGeocodingResponse(json: String): List<SavedCity> {
        val root = JsonParser.parseString(json).asJsonObject
        val results = root.getAsJsonArray("results") ?: return emptyList()
        val seenIds = HashSet<String>()
        return buildList {
            for (el in results) {
                if (!el.isJsonObject) continue
                val obj = el.asJsonObject
                val name = obj.optString("name") ?: continue
                val lat = obj.optDouble("latitude") ?: continue
                val lon = obj.optDouble("longitude") ?: continue
                val rawId = obj.optString("id")
                    ?: String.format(Locale.US, "%.4f_%.4f", lat, lon)
                if (!seenIds.add(rawId)) continue
                add(
                    SavedCity(
                        id = rawId,
                        name = name,
                        admin1 = obj.optString("admin1").orEmpty(),
                        country = obj.optString("country").orEmpty(),
                        countryCode = obj.optString("country_code").orEmpty(),
                        latitude = lat,
                        longitude = lon,
                        timezone = obj.optString("timezone") ?: "auto"
                    )
                )
            }
        }
    }

    fun parseAirQualityResponse(json: String): AirQualitySnapshot? {
        val root = JsonParser.parseString(json).asJsonObject
        val current = root.getAsJsonObject("current") ?: return null
        val snapshot = AirQualitySnapshot(
            europeanAqi = current.optInt("european_aqi"),
            usAqi = current.optInt("us_aqi"),
            pm25 = current.optDouble("pm2_5"),
            pm10 = current.optDouble("pm10"),
            nitrogenDioxide = current.optDouble("nitrogen_dioxide"),
            ozone = current.optDouble("ozone"),
            sulphurDioxide = current.optDouble("sulphur_dioxide"),
            carbonMonoxide = current.optDouble("carbon_monoxide")
        )
        return if (snapshot.europeanAqi == null && snapshot.pm25 == null && snapshot.pm10 == null) {
            null
        } else {
            snapshot
        }
    }

    fun parseForecastResponse(
        city: SavedCity,
        json: String,
        airQuality: AirQualitySnapshot?,
        fetchedAtMillis: Long
    ): WeatherSnapshot {
        val root = JsonParser.parseString(json).asJsonObject
        val timezone = root.optString("timezone") ?: city.timezone
        val currentObj = root.getAsJsonObject("current")
            ?: throw IllegalArgumentException("Missing current weather object")

        val currentTime = currentObj.optString("time").orEmpty()
        val hourlyObj = root.getAsJsonObject("hourly")
        val dailyObj = root.getAsJsonObject("daily")

        val hourlyTimes = hourlyObj?.getAsJsonArray("time")
        val currentHourPrefix = currentTime.take(13) // "yyyy-MM-ddTHH"
        var startHourIndex = 0
        if (hourlyTimes != null && currentHourPrefix.length == 13) {
            for (i in 0 until hourlyTimes.size()) {
                val t = hourlyTimes.optString(i).orEmpty()
                if (t.startsWith(currentHourPrefix)) {
                    startHourIndex = i
                    break
                }
            }
        }

        val currentDewPoint = hourlyObj?.getAsJsonArray("dew_point_2m")?.optDouble(startHourIndex)
        val currentVisibility = hourlyObj?.getAsJsonArray("visibility")?.optDouble(startHourIndex)
        val currentUv = hourlyObj?.getAsJsonArray("uv_index")?.optDouble(startHourIndex)

        val current = CurrentWeather(
            timeIso = currentTime,
            temperatureC = currentObj.optDouble("temperature_2m") ?: 0.0,
            apparentTemperatureC = currentObj.optDouble("apparent_temperature")
                ?: currentObj.optDouble("temperature_2m")
                ?: 0.0,
            humidityPercent = currentObj.optInt("relative_humidity_2m") ?: 0,
            dewPointC = currentDewPoint,
            pressureHpa = currentObj.optDouble("pressure_msl"),
            windSpeedKmh = currentObj.optDouble("wind_speed_10m") ?: 0.0,
            windGustsKmh = currentObj.optDouble("wind_gusts_10m"),
            windDirectionDeg = currentObj.optInt("wind_direction_10m") ?: 0,
            precipitationMm = currentObj.optDouble("precipitation") ?: 0.0,
            cloudCoverPercent = currentObj.optInt("cloud_cover"),
            visibilityMeters = currentVisibility,
            uvIndex = currentUv,
            weatherCode = currentObj.optInt("weather_code") ?: -1,
            isDay = (currentObj.optInt("is_day") ?: 1) == 1
        )

        val hourlyList = buildList {
            if (hourlyObj != null && hourlyTimes != null) {
                val temps = hourlyObj.getAsJsonArray("temperature_2m")
                val apparents = hourlyObj.getAsJsonArray("apparent_temperature")
                val precipProbs = hourlyObj.getAsJsonArray("precipitation_probability")
                val precips = hourlyObj.getAsJsonArray("precipitation")
                val winds = hourlyObj.getAsJsonArray("wind_speed_10m")
                val windDirs = hourlyObj.getAsJsonArray("wind_direction_10m")
                val uvs = hourlyObj.getAsJsonArray("uv_index")
                val codes = hourlyObj.getAsJsonArray("weather_code")
                val isDays = hourlyObj.getAsJsonArray("is_day")

                val endIdx = minOf(hourlyTimes.size(), startHourIndex + 24)
                for (i in startHourIndex until endIdx) {
                    val time = hourlyTimes.optString(i) ?: continue
                    val temp = temps?.optDouble(i) ?: continue
                    add(
                        HourlyForecastItem(
                            timeIso = time,
                            temperatureC = temp,
                            apparentTemperatureC = apparents?.optDouble(i) ?: temp,
                            precipitationProbability = precipProbs?.optInt(i) ?: 0,
                            precipitationMm = precips?.optDouble(i) ?: 0.0,
                            windSpeedKmh = winds?.optDouble(i) ?: 0.0,
                            windDirectionDeg = windDirs?.optInt(i) ?: 0,
                            uvIndex = uvs?.optDouble(i),
                            weatherCode = codes?.optInt(i) ?: -1,
                            isDay = (isDays?.optInt(i) ?: 1) == 1
                        )
                    )
                }
            }
        }

        val dailyList = buildList {
            val dailyDates = dailyObj?.getAsJsonArray("time")
            if (dailyObj != null && dailyDates != null) {
                val codes = dailyObj.getAsJsonArray("weather_code")
                val maxTemps = dailyObj.getAsJsonArray("temperature_2m_max")
                val minTemps = dailyObj.getAsJsonArray("temperature_2m_min")
                val appMax = dailyObj.getAsJsonArray("apparent_temperature_max")
                val appMin = dailyObj.getAsJsonArray("apparent_temperature_min")
                val sunrises = dailyObj.getAsJsonArray("sunrise")
                val sunsets = dailyObj.getAsJsonArray("sunset")
                val uvMaxes = dailyObj.getAsJsonArray("uv_index_max")
                val precipSums = dailyObj.getAsJsonArray("precipitation_sum")
                val precipProbs = dailyObj.getAsJsonArray("precipitation_probability_max")
                val windMaxes = dailyObj.getAsJsonArray("wind_speed_10m_max")
                val windDirs = dailyObj.getAsJsonArray("wind_direction_10m_dominant")

                for (i in 0 until dailyDates.size()) {
                    val date = dailyDates.optString(i) ?: continue
                    val tMax = maxTemps?.optDouble(i) ?: continue
                    val tMin = minTemps?.optDouble(i) ?: continue
                    add(
                        DailyForecastItem(
                            dateIso = date,
                            weatherCode = codes?.optInt(i) ?: -1,
                            tempMaxC = tMax,
                            tempMinC = tMin,
                            apparentTempMaxC = appMax?.optDouble(i),
                            apparentTempMinC = appMin?.optDouble(i),
                            precipitationProbabilityMax = precipProbs?.optInt(i) ?: 0,
                            precipitationSumMm = precipSums?.optDouble(i) ?: 0.0,
                            windSpeedMaxKmh = windMaxes?.optDouble(i) ?: 0.0,
                            windDirectionDominantDeg = windDirs?.optInt(i) ?: 0,
                            uvIndexMax = uvMaxes?.optDouble(i),
                            sunriseIso = sunrises?.optString(i).orEmpty(),
                            sunsetIso = sunsets?.optString(i).orEmpty()
                        )
                    )
                }
            }
        }

        return WeatherSnapshot(
            cityId = city.id,
            cityName = city.name,
            timezone = timezone,
            fetchedAtMillis = fetchedAtMillis,
            current = current,
            hourly = hourlyList,
            daily = dailyList,
            airQuality = airQuality
        )
    }

    private fun httpGet(urlString: String): String {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("HTTP $status")
            }
            BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8)).use { reader ->
                return reader.readText()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun JsonObject.optString(key: String): String? {
        val el = get(key) ?: return null
        return if (el.isJsonNull) null else runCatching { el.asString }.getOrNull()
    }

    private fun JsonObject.optDouble(key: String): Double? {
        val el = get(key) ?: return null
        return if (el.isJsonNull) null else runCatching { el.asDouble }.getOrNull()
    }

    private fun JsonObject.optInt(key: String): Int? {
        val el = get(key) ?: return null
        return if (el.isJsonNull) null else runCatching { el.asInt }.getOrNull()
    }

    private fun JsonArray.optString(index: Int): String? {
        if (index !in 0 until size()) return null
        val el = get(index)
        return if (el.isJsonNull) null else runCatching { el.asString }.getOrNull()
    }

    private fun JsonArray.optDouble(index: Int): Double? {
        if (index !in 0 until size()) return null
        val el = get(index)
        return if (el.isJsonNull) null else runCatching { el.asDouble }.getOrNull()
    }

    private fun JsonArray.optInt(index: Int): Int? {
        if (index !in 0 until size()) return null
        val el = get(index)
        return if (el.isJsonNull) null else runCatching { el.asInt }.getOrNull()
    }
}
