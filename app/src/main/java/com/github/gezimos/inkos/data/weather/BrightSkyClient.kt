package com.github.gezimos.inkos.data.weather

import com.github.gezimos.inkos.data.weather.WeatherHttp.optDouble
import com.github.gezimos.inkos.data.weather.WeatherHttp.optInt
import com.github.gezimos.inkos.data.weather.WeatherHttp.optString
import com.google.gson.JsonParser
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Bright Sky (German Weather Service / DWD) keyless open weather client & parser.
 */
object BrightSkyClient {

    private val isoLocalFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")

    fun fetchWeatherSnapshot(
        city: SavedCity,
        airQuality: AirQualitySnapshot?
    ): WeatherSnapshot {
        val zone = WeatherFormatters.resolveZoneId(city.timezone)
        val today = LocalDate.now(zone)
        val lastDate = today.plusDays(7)
        val lat = String.format(Locale.US, "%.4f", city.latitude)
        val lon = String.format(Locale.US, "%.4f", city.longitude)

        val weatherUrl = "https://api.brightsky.dev/weather" +
            "?lat=$lat&lon=$lon&date=$today&last_date=$lastDate&tz=${java.net.URLEncoder.encode(zone.id, "UTF-8")}"
        val body = WeatherHttp.get(weatherUrl)

        val currentBody = runCatching {
            WeatherHttp.get(
                "https://api.brightsky.dev/current_weather?lat=$lat&lon=$lon&tz=${java.net.URLEncoder.encode(zone.id, "UTF-8")}"
            )
        }.getOrNull()

        return parseResponse(city, body, currentBody, airQuality, System.currentTimeMillis())
    }

    fun parseResponse(
        city: SavedCity,
        weatherJson: String,
        currentJson: String?,
        airQuality: AirQualitySnapshot?,
        fetchedAtMillis: Long
    ): WeatherSnapshot {
        val zone = WeatherFormatters.resolveZoneId(city.timezone)
        val root = JsonParser.parseString(weatherJson).asJsonObject
        val records = root.getAsJsonArray("weather")
            ?: throw IllegalArgumentException("Missing Bright Sky weather array")
        if (records.size() == 0) {
            throw IllegalArgumentException("No Bright Sky data available for this location")
        }

        val nowLocal = java.time.Instant.ofEpochMilli(fetchedAtMillis).atZone(zone).toLocalDateTime()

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

        val dayMap = LinkedHashMap<String, DayAccum>()
        val hourlyItems = mutableListOf<HourlyForecastItem>()
        var closestRecordCurrent: CurrentWeather? = null

        for (i in 0 until records.size()) {
            val obj = records[i].asJsonObject
            val tsRaw = obj.optString("timestamp") ?: continue
            val localDt = runCatching {
                OffsetDateTime.parse(tsRaw).atZoneSameInstant(zone).toLocalDateTime()
            }.getOrNull() ?: continue
            val localIso = localDt.format(isoLocalFmt)
            val dateIso = localIso.substring(0, 10)

            val tempC = obj.optDouble("temperature") ?: continue
            val humidity = obj.optDouble("relative_humidity")?.roundToInt() ?: 0
            val dewPoint = obj.optDouble("dew_point")
            val pressure = obj.optDouble("pressure_msl")
            val windKmh = obj.optDouble("wind_speed") ?: 0.0
            val gustsKmh = obj.optDouble("wind_gust_speed")
            val windDir = obj.optDouble("wind_direction")?.roundToInt() ?: 0
            val precipMm = obj.optDouble("precipitation") ?: 0.0
            val precipProb = obj.optInt("precipitation_probability") ?: 0
            val clouds = obj.optDouble("cloud_cover")?.roundToInt()
            val visibility = obj.optDouble("visibility")
            val (cond, isDay) = WeatherCondition.fromIconSlug(obj.optString("icon"))
            val wmo = cond.toSyntheticWmoCode()
            val apparentC = MetNorwayClient.computeApparentTempC(tempC, humidity, windKmh)

            val isCurrentOrFuture = !localDt.isBefore(nowLocal.minusMinutes(45))
            if (isCurrentOrFuture && closestRecordCurrent == null) {
                closestRecordCurrent = CurrentWeather(
                    timeIso = localIso,
                    temperatureC = tempC,
                    apparentTemperatureC = apparentC,
                    humidityPercent = humidity,
                    dewPointC = dewPoint,
                    pressureHpa = pressure,
                    windSpeedKmh = windKmh,
                    windGustsKmh = gustsKmh,
                    windDirectionDeg = windDir,
                    precipitationMm = precipMm,
                    cloudCoverPercent = clouds,
                    visibilityMeters = visibility,
                    uvIndex = null,
                    weatherCode = wmo,
                    isDay = isDay
                )
            }

            if (isCurrentOrFuture && hourlyItems.size < 24) {
                hourlyItems.add(
                    HourlyForecastItem(
                        timeIso = localIso,
                        temperatureC = tempC,
                        apparentTemperatureC = apparentC,
                        precipitationProbability = precipProb,
                        precipitationMm = precipMm,
                        windSpeedKmh = windKmh,
                        windDirectionDeg = windDir,
                        uvIndex = null,
                        weatherCode = wmo,
                        isDay = isDay
                    )
                )
            }

            val acc = dayMap.getOrPut(dateIso) { DayAccum(dateIso) }
            acc.minC = minOf(acc.minC, tempC)
            acc.maxC = maxOf(acc.maxC, tempC)
            acc.maxProb = maxOf(acc.maxProb, precipProb)
            acc.sumMm += precipMm
            if (windKmh > acc.maxWindKmh) {
                acc.maxWindKmh = windKmh
                acc.windDirDeg = windDir
            }
            if (localDt.hour in 11..15 && acc.middayCode == null) {
                acc.middayCode = wmo
            }
            acc.fallbackCode = wmo
        }

        val parsedCurrentFromEndpoint = currentJson?.let { parseCurrentEndpoint(it, zone) }
        val resolvedCurrent = parsedCurrentFromEndpoint
            ?: closestRecordCurrent
            ?: throw IllegalArgumentException("No valid Bright Sky weather points")

        val dailyItems = dayMap.values.take(10).map { acc ->
            val (sunrise, sunset) = WeatherFormatters.computeSunriseSunsetIso(
                city.latitude, city.longitude, acc.dateIso, zone
            )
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

        return WeatherSnapshot(
            cityId = city.id,
            cityName = city.name,
            timezone = zone.id,
            fetchedAtMillis = fetchedAtMillis,
            current = resolvedCurrent,
            hourly = hourlyItems,
            daily = dailyItems,
            airQuality = airQuality,
            providerId = WeatherProvider.BRIGHT_SKY.name
        )
    }

    private fun parseCurrentEndpoint(json: String, zone: java.time.ZoneId): CurrentWeather? {
        return runCatching {
            val obj = JsonParser.parseString(json).asJsonObject.getAsJsonObject("weather") ?: return null
            val tsRaw = obj.optString("timestamp") ?: return null
            val localIso = OffsetDateTime.parse(tsRaw).atZoneSameInstant(zone).toLocalDateTime().format(isoLocalFmt)
            val tempC = obj.optDouble("temperature") ?: return null
            val humidity = obj.optDouble("relative_humidity")?.roundToInt() ?: 0
            val windKmh = obj.optDouble("wind_speed_10") ?: obj.optDouble("wind_speed") ?: 0.0
            val gustsKmh = obj.optDouble("wind_gust_speed_10") ?: obj.optDouble("wind_gust_speed")
            val windDir = (obj.optDouble("wind_direction_10") ?: obj.optDouble("wind_direction"))?.roundToInt() ?: 0
            val (cond, isDay) = WeatherCondition.fromIconSlug(obj.optString("icon"))
            CurrentWeather(
                timeIso = localIso,
                temperatureC = tempC,
                apparentTemperatureC = MetNorwayClient.computeApparentTempC(tempC, humidity, windKmh),
                humidityPercent = humidity,
                dewPointC = obj.optDouble("dew_point"),
                pressureHpa = obj.optDouble("pressure_msl"),
                windSpeedKmh = windKmh,
                windGustsKmh = gustsKmh,
                windDirectionDeg = windDir,
                precipitationMm = obj.optDouble("precipitation_10") ?: obj.optDouble("precipitation") ?: 0.0,
                cloudCoverPercent = obj.optDouble("cloud_cover")?.roundToInt(),
                visibilityMeters = obj.optDouble("visibility"),
                uvIndex = null,
                weatherCode = cond.toSyntheticWmoCode(),
                isDay = isDay
            )
        }.getOrNull()
    }
}
