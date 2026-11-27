package com.github.gezimos.inkos.data.weather

import com.github.gezimos.inkos.data.weather.WeatherHttp.optDouble
import com.github.gezimos.inkos.data.weather.WeatherHttp.optInt
import com.github.gezimos.inkos.data.weather.WeatherHttp.optString
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.nio.charset.Charset
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * AEMET OpenData (Agencia Estatal de Meteorología — Spain) client & parser.
 * Implements AEMET's two-step HATEOAS flow (`api_key` header -> `datos` URL in ISO-8859-15).
 * Requires AEMET_API_KEY configured via AI Studio Secrets / BuildConfig.
 */
object AemetClient {

    private val aemetCharset: Charset = runCatching { Charset.forName("ISO-8859-15") }
        .getOrElse { Charsets.ISO_8859_1 }
    private val madridZone: ZoneId = ZoneId.of("Europe/Madrid")
    private val isoLocalFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")
    private const val MUNICIPIOS_TTL_MS = 30L * 24L * 60L * 60L * 1000L
    private const val MAX_SPAIN_DISTANCE_KM = 85.0

    data class AemetMunicipio(
        val code5: String,
        val name: String,
        val lat: Double,
        val lon: Double
    )

    fun fetchWeatherSnapshot(
        city: SavedCity,
        apiKey: String,
        cacheDir: File,
        airQuality: AirQualitySnapshot?
    ): WeatherSnapshot {
        val municipio = resolveNearestMunicipio(city, apiKey, cacheDir)
        val dailyJson = fetchAemetDatos(
            "https://opendata.aemet.es/opendata/api/prediccion/especifica/municipio/diaria/${municipio.code5}",
            apiKey
        )
        val hourlyJson = runCatching {
            fetchAemetDatos(
                "https://opendata.aemet.es/opendata/api/prediccion/especifica/municipio/horaria/${municipio.code5}",
                apiKey
            )
        }.getOrNull()

        return parseResponse(
            city = city,
            dailyJson = dailyJson,
            hourlyJson = hourlyJson,
            airQuality = airQuality,
            fetchedAtMillis = System.currentTimeMillis()
        )
    }

    private fun resolveNearestMunicipio(city: SavedCity, apiKey: String, cacheDir: File): AemetMunicipio {
        val cacheFile = File(cacheDir, "aemet_municipios.json")
        val rawJson = if (cacheFile.exists() && (System.currentTimeMillis() - cacheFile.lastModified()) < MUNICIPIOS_TTL_MS) {
            cacheFile.readText(Charsets.UTF_8)
        } else {
            val fresh = fetchAemetDatos("https://opendata.aemet.es/opendata/api/maestro/municipios", apiKey)
            runCatching { cacheFile.writeText(fresh, Charsets.UTF_8) }
            fresh
        }
        val municipios = parseMunicipiosList(rawJson)
        val nearest = findNearestMunicipio(city.latitude, city.longitude, municipios)
            ?: throw IllegalStateException("AEMET solo cubre municipios de España")
        return nearest
    }

    private fun fetchAemetDatos(endpointUrl: String, apiKey: String): String {
        val metaRaw = WeatherHttp.get(
            urlString = endpointUrl,
            headers = mapOf("api_key" to apiKey),
            charset = Charsets.UTF_8
        )
        val meta = JsonParser.parseString(metaRaw).asJsonObject
        val estado = meta.optInt("estado") ?: 200
        if (estado != 200) {
            val desc = meta.optString("descripcion") ?: "AEMET error $estado"
            throw IllegalStateException(desc)
        }
        val datosUrl = meta.optString("datos")
            ?: throw IllegalStateException("AEMET response missing datos URL")
        return WeatherHttp.get(urlString = datosUrl, charset = aemetCharset)
    }

    fun parseMunicipiosList(json: String): List<AemetMunicipio> {
        val arr = JsonParser.parseString(json).asJsonArray
        return buildList {
            for (el in arr) {
                if (!el.isJsonObject) continue
                val obj = el.asJsonObject
                val idRaw = obj.optString("id") ?: continue
                val code5 = idRaw.removePrefix("id").trim()
                if (code5.length != 5) continue
                val lat = obj.optString("latitud_dec")?.toDoubleOrNull() ?: continue
                val lon = obj.optString("longitud_dec")?.toDoubleOrNull() ?: continue
                val name = obj.optString("nombre").orEmpty()
                add(AemetMunicipio(code5 = code5, name = name, lat = lat, lon = lon))
            }
        }
    }

    fun findNearestMunicipio(
        latitude: Double,
        longitude: Double,
        municipios: List<AemetMunicipio>
    ): AemetMunicipio? {
        var best: AemetMunicipio? = null
        var bestDist = Double.POSITIVE_INFINITY
        for (m in municipios) {
            val d = haversineKm(latitude, longitude, m.lat, m.lon)
            if (d < bestDist) {
                bestDist = d
                best = m
            }
        }
        return if (bestDist <= MAX_SPAIN_DISTANCE_KM) best else null
    }

    fun parseResponse(
        city: SavedCity,
        dailyJson: String,
        hourlyJson: String?,
        airQuality: AirQualitySnapshot?,
        fetchedAtMillis: Long
    ): WeatherSnapshot {
        val zone = WeatherFormatters.resolveZoneId(city.timezone.takeIf { it != "auto" } ?: madridZone.id)
        val nowLocal = Instant.ofEpochMilli(fetchedAtMillis).atZone(zone).toLocalDateTime()

        val sunriseSunsetByDate = mutableMapOf<String, Pair<String, String>>()
        val hourlyItems = if (!hourlyJson.isNullOrBlank()) {
            parseHourlyList(hourlyJson, nowLocal, sunriseSunsetByDate)
        } else {
            emptyList()
        }

        val dailyItems = parseDailyList(dailyJson, city, zone, sunriseSunsetByDate)

        val current = buildCurrentWeather(hourlyItems, dailyItems, nowLocal)

        return WeatherSnapshot(
            cityId = city.id,
            cityName = city.name,
            timezone = zone.id,
            fetchedAtMillis = fetchedAtMillis,
            current = current,
            hourly = hourlyItems.take(24),
            daily = dailyItems,
            airQuality = airQuality,
            providerId = WeatherProvider.AEMET.name
        )
    }

    private fun parseHourlyList(
        hourlyJson: String,
        nowLocal: LocalDateTime,
        sunriseSunsetOut: MutableMap<String, Pair<String, String>>
    ): List<HourlyForecastItem> {
        val arr = JsonParser.parseString(hourlyJson).asJsonArray
        if (arr.size() == 0) return emptyList()
        val dias = arr[0].asJsonObject
            .getAsJsonObject("prediccion")
            ?.getAsJsonArray("dia") ?: return emptyList()

        val all = mutableListOf<HourlyForecastItem>()
        for (i in 0 until dias.size()) {
            val dia = dias[i].asJsonObject
            val fecha = dia.optString("fecha")?.take(10) ?: continue
            val orto = dia.optString("orto")
            val ocaso = dia.optString("ocaso")
            if (!orto.isNullOrBlank() && !ocaso.isNullOrBlank()) {
                sunriseSunsetOut[fecha] = "${fecha}T${orto.take(5)}" to "${fecha}T${ocaso.take(5)}"
            }

            val tempByHour = extractHourlyMap(dia.getAsJsonArray("temperatura"))
            val feelsByHour = extractHourlyMap(dia.getAsJsonArray("sensTermica"))
            val skyByHour = extractHourlyMap(dia.getAsJsonArray("estadoCielo"))
            val precipByHour = extractHourlyMap(dia.getAsJsonArray("precipitacion"))
            val probRanges = extractPeriodRanges(dia.getAsJsonArray("probPrecipitacion"))
            val windByHour = extractHourlyWind(dia.getAsJsonArray("vientoAndRachaMax"))

            val sortedHours = tempByHour.keys.sorted()
            for (hour in sortedHours) {
                val temp = tempByHour[hour]?.toDoubleOrNull() ?: continue
                val hInt = hour.toIntOrNull() ?: continue
                val localDt = runCatching {
                    LocalDateTime.parse("${fecha}T${String.format("%02d", hInt)}:00")
                }.getOrNull() ?: continue
                if (localDt.isBefore(nowLocal.minusMinutes(45))) continue

                val feels = feelsByHour[hour]?.toDoubleOrNull() ?: temp
                val (cond, isDay) = WeatherCondition.fromAemetSkyCode(skyByHour[hour])
                val precipRaw = precipByHour[hour]
                val precipMm = if (precipRaw.equals("Ip", ignoreCase = true)) 0.1 else (precipRaw?.toDoubleOrNull() ?: 0.0)
                val prob = findProbForHour(probRanges, hInt)
                val (wSpeed, wDir) = windByHour[hour] ?: (0.0 to 0)

                all.add(
                    HourlyForecastItem(
                        timeIso = localDt.format(isoLocalFmt),
                        temperatureC = temp,
                        apparentTemperatureC = feels,
                        precipitationProbability = prob,
                        precipitationMm = precipMm,
                        windSpeedKmh = wSpeed,
                        windDirectionDeg = wDir,
                        uvIndex = null,
                        weatherCode = cond.toSyntheticWmoCode(),
                        isDay = isDay
                    )
                )
            }
        }
        return all
    }

    private fun parseDailyList(
        dailyJson: String,
        city: SavedCity,
        zone: ZoneId,
        sunriseSunsetByDate: Map<String, Pair<String, String>>
    ): List<DailyForecastItem> {
        val arr = JsonParser.parseString(dailyJson).asJsonArray
        if (arr.size() == 0) throw IllegalArgumentException("Empty AEMET daily forecast")
        val dias = arr[0].asJsonObject
            .getAsJsonObject("prediccion")
            ?.getAsJsonArray("dia")
            ?: throw IllegalArgumentException("Missing AEMET prediccion.dia")

        return buildList {
            for (i in 0 until dias.size()) {
                val dia = dias[i].asJsonObject
                val dateIso = dia.optString("fecha")?.take(10) ?: continue
                val tempObj = dia.getAsJsonObject("temperatura") ?: continue
                val maxC = tempObj.optDouble("maxima") ?: continue
                val minC = tempObj.optDouble("minima") ?: continue
                val feelsObj = dia.getAsJsonObject("sensTermica")

                val skyCode = pickPreferredValue(dia.getAsJsonArray("estadoCielo"))
                val (cond, _) = WeatherCondition.fromAemetSkyCode(skyCode)
                val maxProb = extractMaxIntValue(dia.getAsJsonArray("probPrecipitacion"))
                val (maxWind, domDir) = extractDailyMaxWind(dia.getAsJsonArray("viento"))
                val uvMax = dia.optDouble("uvMax")

                val (sunrise, sunset) = sunriseSunsetByDate[dateIso]
                    ?: WeatherFormatters.computeSunriseSunsetIso(city.latitude, city.longitude, dateIso, zone)

                add(
                    DailyForecastItem(
                        dateIso = dateIso,
                        weatherCode = cond.toSyntheticWmoCode(),
                        tempMaxC = maxC,
                        tempMinC = minC,
                        apparentTempMaxC = feelsObj?.optDouble("maxima"),
                        apparentTempMinC = feelsObj?.optDouble("minima"),
                        precipitationProbabilityMax = maxProb,
                        precipitationSumMm = 0.0,
                        windSpeedMaxKmh = maxWind,
                        windDirectionDominantDeg = domDir,
                        uvIndexMax = uvMax,
                        sunriseIso = sunrise,
                        sunsetIso = sunset
                    )
                )
            }
        }
    }

    private fun buildCurrentWeather(
        hourly: List<HourlyForecastItem>,
        daily: List<DailyForecastItem>,
        nowLocal: LocalDateTime
    ): CurrentWeather {
        val firstHour = hourly.firstOrNull()
        val today = daily.firstOrNull()
        if (firstHour != null) {
            return CurrentWeather(
                timeIso = firstHour.timeIso,
                temperatureC = firstHour.temperatureC,
                apparentTemperatureC = firstHour.apparentTemperatureC,
                humidityPercent = 0,
                dewPointC = null,
                pressureHpa = null,
                windSpeedKmh = firstHour.windSpeedKmh,
                windGustsKmh = null,
                windDirectionDeg = firstHour.windDirectionDeg,
                precipitationMm = firstHour.precipitationMm,
                cloudCoverPercent = null,
                visibilityMeters = null,
                uvIndex = today?.uvIndexMax,
                weatherCode = firstHour.weatherCode,
                isDay = firstHour.isDay
            )
        }
        val midTemp = if (today != null) (today.tempMaxC + today.tempMinC) / 2.0 else 0.0
        return CurrentWeather(
            timeIso = nowLocal.format(isoLocalFmt),
            temperatureC = midTemp,
            apparentTemperatureC = midTemp,
            humidityPercent = 0,
            dewPointC = null,
            pressureHpa = null,
            windSpeedKmh = today?.windSpeedMaxKmh ?: 0.0,
            windGustsKmh = null,
            windDirectionDeg = today?.windDirectionDominantDeg ?: 0,
            precipitationMm = 0.0,
            cloudCoverPercent = null,
            visibilityMeters = null,
            uvIndex = today?.uvIndexMax,
            weatherCode = today?.weatherCode ?: -1,
            isDay = nowLocal.hour in 7..20
        )
    }

    private fun extractHourlyMap(arr: JsonArray?): Map<String, String> {
        if (arr == null) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (el in arr) {
            if (!el.isJsonObject) continue
            val o = el.asJsonObject
            val period = o.optString("periodo") ?: continue
            val value = o.optString("value") ?: continue
            if (period.length <= 2) {
                map[period.padStart(2, '0')] = value
            }
        }
        return map
    }

    private fun extractPeriodRanges(arr: JsonArray?): List<Triple<Int, Int, Int>> {
        if (arr == null) return emptyList()
        return buildList {
            for (el in arr) {
                if (!el.isJsonObject) continue
                val o = el.asJsonObject
                val p = o.optString("periodo") ?: continue
                val v = o.optString("value")?.toIntOrNull() ?: continue
                if (p.length == 4) {
                    val s = p.substring(0, 2).toIntOrNull() ?: continue
                    val e = p.substring(2, 4).toIntOrNull() ?: continue
                    add(Triple(s, e, v))
                }
            }
        }
    }

    private fun findProbForHour(ranges: List<Triple<Int, Int, Int>>, hour: Int): Int {
        for ((s, e, v) in ranges) {
            if (hour in s until e || (e <= s && (hour >= s || hour < e))) return v
        }
        return 0
    }

    private fun extractHourlyWind(arr: JsonArray?): Map<String, Pair<Double, Int>> {
        if (arr == null) return emptyMap()
        val map = LinkedHashMap<String, Pair<Double, Int>>()
        for (el in arr) {
            if (!el.isJsonObject) continue
            val o = el.asJsonObject
            val period = o.optString("periodo") ?: continue
            val velArr = o.getAsJsonArray("velocidad") ?: continue
            val dirArr = o.getAsJsonArray("direccion")
            val speed = if (velArr.size() > 0) velArr[0].asString.toDoubleOrNull() ?: 0.0 else 0.0
            val dirStr = if (dirArr != null && dirArr.size() > 0) dirArr[0].asString else ""
            map[period.padStart(2, '0')] = speed to spanishCardinalToDegrees(dirStr)
        }
        return map
    }

    private fun pickPreferredValue(arr: JsonArray?): String? {
        if (arr == null || arr.size() == 0) return null
        var fallback: String? = null
        for (el in arr) {
            if (!el.isJsonObject) continue
            val o = el.asJsonObject
            val v = o.optString("value")?.takeIf { it.isNotBlank() } ?: continue
            val p = o.optString("periodo").orEmpty()
            if (p == "00-24") return v
            if (p == "12-24" && fallback == null) fallback = v
            if (fallback == null) fallback = v
        }
        return fallback
    }

    private fun extractMaxIntValue(arr: JsonArray?): Int {
        if (arr == null) return 0
        var maxVal = 0
        for (el in arr) {
            if (!el.isJsonObject) continue
            val v = el.asJsonObject.optInt("value") ?: continue
            if (v > maxVal) maxVal = v
        }
        return maxVal.coerceIn(0, 100)
    }

    private fun extractDailyMaxWind(arr: JsonArray?): Pair<Double, Int> {
        if (arr == null) return 0.0 to 0
        var bestSpeed = 0.0
        var bestDir = 0
        for (el in arr) {
            if (!el.isJsonObject) continue
            val o: JsonObject = el.asJsonObject
            val speed = o.optDouble("velocidad") ?: 0.0
            if (speed >= bestSpeed) {
                bestSpeed = speed
                bestDir = spanishCardinalToDegrees(o.optString("direccion").orEmpty())
            }
        }
        return bestSpeed to bestDir
    }

    internal fun spanishCardinalToDegrees(dir: String): Int = when (dir.trim().uppercase()) {
        "N" -> 0
        "NE" -> 45
        "E" -> 90
        "SE" -> 135
        "S" -> 180
        "SO", "SW" -> 225
        "O", "W" -> 270
        "NO", "NW" -> 315
        else -> 0
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }
}
