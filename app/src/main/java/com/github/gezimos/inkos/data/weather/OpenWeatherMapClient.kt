package com.github.gezimos.inkos.data.weather

import com.github.gezimos.inkos.data.weather.WeatherHttp.optDouble
import com.github.gezimos.inkos.data.weather.WeatherHttp.optInt
import com.github.gezimos.inkos.data.weather.WeatherHttp.optLong
import com.github.gezimos.inkos.data.weather.WeatherHttp.optString
import com.google.gson.JsonParser
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * OpenWeatherMap 2.5 free-tier client & parser (current + 5-day/3h forecast + air pollution).
 * Requires OPENWEATHER_API_KEY configured via AI Studio Secrets / BuildConfig.
 */
object OpenWeatherMapClient {

    private val isoLocalFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")

    fun fetchWeatherSnapshot(
        city: SavedCity,
        apiKey: String,
        includeAirQuality: Boolean
    ): WeatherSnapshot {
        val lat = String.format(Locale.US, "%.4f", city.latitude)
        val lon = String.format(Locale.US, "%.4f", city.longitude)

        val currentUrl = "https://api.openweathermap.org/data/2.5/weather" +
            "?lat=$lat&lon=$lon&units=metric&appid=$apiKey"
        val forecastUrl = "https://api.openweathermap.org/data/2.5/forecast" +
            "?lat=$lat&lon=$lon&units=metric&appid=$apiKey"

        val currentBody = WeatherHttp.get(currentUrl)
        val forecastBody = WeatherHttp.get(forecastUrl)
        val airBody = if (includeAirQuality) {
            runCatching {
                WeatherHttp.get(
                    "https://api.openweathermap.org/data/2.5/air_pollution?lat=$lat&lon=$lon&appid=$apiKey"
                )
            }.getOrNull()
        } else {
            null
        }

        return parseResponse(
            city = city,
            currentJson = currentBody,
            forecastJson = forecastBody,
            airJson = airBody,
            fetchedAtMillis = System.currentTimeMillis()
        )
    }

    fun parseResponse(
        city: SavedCity,
        currentJson: String,
        forecastJson: String,
        airJson: String?,
        fetchedAtMillis: Long
    ): WeatherSnapshot {
        val curRoot = JsonParser.parseString(currentJson).asJsonObject
        val offsetSec = curRoot.optInt("timezone") ?: 0
        val offset = ZoneOffset.ofTotalSeconds(offsetSec)

        val main = curRoot.getAsJsonObject("main")
            ?: throw IllegalArgumentException("Missing OpenWeatherMap main object")
        val wind = curRoot.getAsJsonObject("wind")
        val clouds = curRoot.getAsJsonObject("clouds")
        val sys = curRoot.getAsJsonObject("sys")
        val rain = curRoot.getAsJsonObject("rain")
        val snow = curRoot.getAsJsonObject("snow")
        val weatherArr = curRoot.getAsJsonArray("weather")
        val weatherFirst = weatherArr?.takeIf { it.size() > 0 }?.get(0)?.asJsonObject
        val (curCond, curIsDay) = WeatherCondition.fromOpenWeatherId(
            id = weatherFirst?.optInt("id") ?: -1,
            icon = weatherFirst?.optString("icon")
        )

        val dtSec = curRoot.optLong("dt") ?: (fetchedAtMillis / 1000L)
        val currentLocalIso = Instant.ofEpochSecond(dtSec).atOffset(offset).toLocalDateTime().format(isoLocalFmt)
        val tempC = main.optDouble("temp") ?: 0.0
        val feelsC = main.optDouble("feels_like") ?: tempC
        val humidity = main.optInt("humidity") ?: 0
        val windMs = wind?.optDouble("speed") ?: 0.0
        val windKmh = windMs * 3.6
        val gustsKmh = wind?.optDouble("gust")?.times(3.6)
        val precipMm = (rain?.optDouble("1h") ?: 0.0) + (snow?.optDouble("1h") ?: 0.0)

        val current = CurrentWeather(
            timeIso = currentLocalIso,
            temperatureC = tempC,
            apparentTemperatureC = feelsC,
            humidityPercent = humidity,
            dewPointC = estimateDewPointC(tempC, humidity),
            pressureHpa = main.optDouble("pressure"),
            windSpeedKmh = windKmh,
            windGustsKmh = gustsKmh,
            windDirectionDeg = wind?.optInt("deg") ?: 0,
            precipitationMm = precipMm,
            cloudCoverPercent = clouds?.optInt("all"),
            visibilityMeters = curRoot.optDouble("visibility"),
            uvIndex = null,
            weatherCode = curCond.toSyntheticWmoCode(),
            isDay = curIsDay
        )

        val todaySunriseIso = sys?.optLong("sunrise")?.let {
            Instant.ofEpochSecond(it).atOffset(offset).toLocalDateTime().format(isoLocalFmt)
        }.orEmpty()
        val todaySunsetIso = sys?.optLong("sunset")?.let {
            Instant.ofEpochSecond(it).atOffset(offset).toLocalDateTime().format(isoLocalFmt)
        }.orEmpty()

        val fcRoot = JsonParser.parseString(forecastJson).asJsonObject
        val list = fcRoot.getAsJsonArray("list")

        data class DayAccum(
            val dateIso: String,
            var minC: Double = Double.POSITIVE_INFINITY,
            var maxC: Double = Double.NEGATIVE_INFINITY,
            var maxProb: Int = 0,
            var sumMm: Double = 0.0,
            var maxWindKmh: Double = 0.0,
            var windDirDeg: Int = 0,
            var middayCode: Int? = null,
            var fallbackCode: Int = 0
        )

        val hourlyItems = mutableListOf<HourlyForecastItem>()
        val dayMap = LinkedHashMap<String, DayAccum>()
        val todayDate = currentLocalIso.substring(0, 10)

        if (list != null) {
            for (i in 0 until list.size()) {
                val item = list[i].asJsonObject
                val itemDt = item.optLong("dt") ?: continue
                val localDt = Instant.ofEpochSecond(itemDt).atOffset(offset).toLocalDateTime()
                val localIso = localDt.format(isoLocalFmt)
                val dateIso = localIso.substring(0, 10)
                val itemMain = item.getAsJsonObject("main") ?: continue
                val itemWind = item.getAsJsonObject("wind")
                val itemRain = item.getAsJsonObject("rain")
                val itemSnow = item.getAsJsonObject("snow")
                val itemW = item.getAsJsonArray("weather")?.takeIf { it.size() > 0 }?.get(0)?.asJsonObject

                val t = itemMain.optDouble("temp") ?: continue
                val feels = itemMain.optDouble("feels_like") ?: t
                val tMin = itemMain.optDouble("temp_min") ?: t
                val tMax = itemMain.optDouble("temp_max") ?: t
                val pop = ((item.optDouble("pop") ?: 0.0) * 100.0).roundToInt().coerceIn(0, 100)
                val mm = (itemRain?.optDouble("3h") ?: 0.0) + (itemSnow?.optDouble("3h") ?: 0.0)
                val wKmh = (itemWind?.optDouble("speed") ?: 0.0) * 3.6
                val wDir = itemWind?.optInt("deg") ?: 0
                val (cond, isDay) = WeatherCondition.fromOpenWeatherId(
                    id = itemW?.optInt("id") ?: -1,
                    icon = itemW?.optString("icon")
                )
                val wmo = cond.toSyntheticWmoCode()

                if (hourlyItems.size < 16) {
                    hourlyItems.add(
                        HourlyForecastItem(
                            timeIso = localIso,
                            temperatureC = t,
                            apparentTemperatureC = feels,
                            precipitationProbability = pop,
                            precipitationMm = mm,
                            windSpeedKmh = wKmh,
                            windDirectionDeg = wDir,
                            uvIndex = null,
                            weatherCode = wmo,
                            isDay = isDay
                        )
                    )
                }

                val acc = dayMap.getOrPut(dateIso) { DayAccum(dateIso) }
                acc.minC = minOf(acc.minC, tMin, t)
                acc.maxC = maxOf(acc.maxC, tMax, t)
                acc.maxProb = maxOf(acc.maxProb, pop)
                acc.sumMm += mm
                if (wKmh > acc.maxWindKmh) {
                    acc.maxWindKmh = wKmh
                    acc.windDirDeg = wDir
                }
                if (localDt.hour in 11..15 && acc.middayCode == null) {
                    acc.middayCode = wmo
                }
                acc.fallbackCode = wmo
            }
        }

        val dailyItems = dayMap.values.map { acc ->
            val (sunrise, sunset) = if (acc.dateIso == todayDate && todaySunriseIso.isNotBlank()) {
                todaySunriseIso to todaySunsetIso
            } else {
                WeatherFormatters.computeSunriseSunsetIso(city.latitude, city.longitude, acc.dateIso, offset)
            }
            DailyForecastItem(
                dateIso = acc.dateIso,
                weatherCode = acc.middayCode ?: acc.fallbackCode,
                tempMaxC = acc.maxC,
                tempMinC = acc.minC,
                apparentTempMaxC = null,
                apparentTempMinC = null,
                precipitationProbabilityMax = acc.maxProb,
                precipitationSumMm = acc.sumMm,
                windSpeedMaxKmh = acc.maxWindKmh,
                windDirectionDominantDeg = acc.windDirDeg,
                uvIndexMax = null,
                sunriseIso = sunrise,
                sunsetIso = sunset
            )
        }

        val airQuality = airJson?.let { parseAirPollution(it) }

        return WeatherSnapshot(
            cityId = city.id,
            cityName = city.name,
            timezone = offset.id,
            fetchedAtMillis = fetchedAtMillis,
            current = current,
            hourly = hourlyItems,
            daily = dailyItems,
            airQuality = airQuality,
            providerId = WeatherProvider.OPEN_WEATHER.name
        )
    }

    fun parseAirPollution(json: String): AirQualitySnapshot? {
        return runCatching {
            val root = JsonParser.parseString(json).asJsonObject
            val first = root.getAsJsonArray("list")?.takeIf { it.size() > 0 }?.get(0)?.asJsonObject
                ?: return null
            val owmAqi = first.getAsJsonObject("main")?.optInt("aqi") // 1..5
            val comp = first.getAsJsonObject("components")
            // Map OWM 1..5 qualitative AQI onto European AQI numeric scale (10, 30, 50, 75, 105)
            val mappedEaqi = when (owmAqi) {
                1 -> 15
                2 -> 35
                3 -> 55
                4 -> 75
                5 -> 105
                else -> null
            }
            AirQualitySnapshot(
                europeanAqi = mappedEaqi,
                usAqi = null,
                pm25 = comp?.optDouble("pm2_5"),
                pm10 = comp?.optDouble("pm10"),
                nitrogenDioxide = comp?.optDouble("no2"),
                ozone = comp?.optDouble("o3"),
                sulphurDioxide = comp?.optDouble("so2"),
                carbonMonoxide = comp?.optDouble("co")
            )
        }.getOrNull()
    }

    private fun estimateDewPointC(tempC: Double, humidity: Int): Double? {
        if (humidity <= 0) return null
        val a = 17.27
        val b = 237.7
        val alpha = ((a * tempC) / (b + tempC)) + kotlin.math.ln(humidity / 100.0)
        return (b * alpha) / (a - alpha)
    }
}
