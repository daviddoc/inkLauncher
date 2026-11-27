package com.github.gezimos.inkos.data.weather

import com.github.gezimos.inkos.data.weather.WeatherHttp.optDouble
import com.github.gezimos.inkos.data.weather.WeatherHttp.optInt
import com.github.gezimos.inkos.data.weather.WeatherHttp.optLong
import com.github.gezimos.inkos.data.weather.WeatherHttp.optString
import com.google.gson.JsonParser
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pirate Weather (Dark Sky compatible) client & JSON parser using `units=si`.
 * Requires PIRATEWEATHER_API_KEY configured via AI Studio Secrets / BuildConfig.
 */
object PirateWeatherClient {

    private val isoLocalFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")

    fun fetchWeatherSnapshot(
        city: SavedCity,
        apiKey: String,
        airQuality: AirQualitySnapshot?
    ): WeatherSnapshot {
        val lat = String.format(Locale.US, "%.4f", city.latitude)
        val lon = String.format(Locale.US, "%.4f", city.longitude)
        val url = "https://api.pirateweather.net/forecast/$apiKey/$lat,$lon?units=si&exclude=minutely,alerts"
        val body = WeatherHttp.get(url)
        return parseResponse(city, body, airQuality, System.currentTimeMillis())
    }

    fun parseResponse(
        city: SavedCity,
        json: String,
        airQuality: AirQualitySnapshot?,
        fetchedAtMillis: Long
    ): WeatherSnapshot {
        val root = JsonParser.parseString(json).asJsonObject
        val tzName = root.optString("timezone") ?: city.timezone
        val zone = WeatherFormatters.resolveZoneId(tzName)

        val curObj = root.getAsJsonObject("currently")
            ?: throw IllegalArgumentException("Missing Pirate Weather currently object")

        val curTimeSec = curObj.optLong("time") ?: (fetchedAtMillis / 1000L)
        val curLocalIso = Instant.ofEpochSecond(curTimeSec).atZone(zone).toLocalDateTime().format(isoLocalFmt)
        val (curCond, curIsDay) = WeatherCondition.fromIconSlug(curObj.optString("icon"))
        val curTemp = curObj.optDouble("temperature") ?: 0.0
        val curApparent = curObj.optDouble("apparentTemperature") ?: curTemp
        val curHumidity = ((curObj.optDouble("humidity") ?: 0.0) * 100.0).roundToInt().coerceIn(0, 100)
        // With units=si, windSpeed & windGust are m/s, visibility is km
        val curWindKmh = (curObj.optDouble("windSpeed") ?: 0.0) * 3.6
        val curGustKmh = curObj.optDouble("windGust")?.times(3.6)
        val curVisMeters = curObj.optDouble("visibility")?.times(1000.0)
        val curClouds = curObj.optDouble("cloudCover")?.times(100.0)?.roundToInt()?.coerceIn(0, 100)

        val current = CurrentWeather(
            timeIso = curLocalIso,
            temperatureC = curTemp,
            apparentTemperatureC = curApparent,
            humidityPercent = curHumidity,
            dewPointC = curObj.optDouble("dewPoint"),
            pressureHpa = curObj.optDouble("pressure"),
            windSpeedKmh = curWindKmh,
            windGustsKmh = curGustKmh,
            windDirectionDeg = curObj.optInt("windBearing") ?: 0,
            precipitationMm = curObj.optDouble("precipIntensity") ?: 0.0,
            cloudCoverPercent = curClouds,
            visibilityMeters = curVisMeters,
            uvIndex = curObj.optDouble("uvIndex"),
            weatherCode = curCond.toSyntheticWmoCode(),
            isDay = curIsDay
        )

        val hourlyData = root.getAsJsonObject("hourly")?.getAsJsonArray("data")
        val hourlyItems = buildList {
            if (hourlyData != null) {
                for (i in 0 until minOf(hourlyData.size(), 24)) {
                    val h = hourlyData[i].asJsonObject
                    val tSec = h.optLong("time") ?: continue
                    val localIso = Instant.ofEpochSecond(tSec).atZone(zone).toLocalDateTime().format(isoLocalFmt)
                    val temp = h.optDouble("temperature") ?: continue
                    val (cond, isDay) = WeatherCondition.fromIconSlug(h.optString("icon"))
                    add(
                        HourlyForecastItem(
                            timeIso = localIso,
                            temperatureC = temp,
                            apparentTemperatureC = h.optDouble("apparentTemperature") ?: temp,
                            precipitationProbability = ((h.optDouble("precipProbability") ?: 0.0) * 100.0)
                                .roundToInt().coerceIn(0, 100),
                            precipitationMm = h.optDouble("precipIntensity") ?: 0.0,
                            windSpeedKmh = (h.optDouble("windSpeed") ?: 0.0) * 3.6,
                            windDirectionDeg = h.optInt("windBearing") ?: 0,
                            uvIndex = h.optDouble("uvIndex"),
                            weatherCode = cond.toSyntheticWmoCode(),
                            isDay = isDay
                        )
                    )
                }
            }
        }

        val dailyData = root.getAsJsonObject("daily")?.getAsJsonArray("data")
        val dailyItems = buildList {
            if (dailyData != null) {
                for (i in 0 until minOf(dailyData.size(), 10)) {
                    val d = dailyData[i].asJsonObject
                    val tSec = d.optLong("time") ?: continue
                    val dateIso = Instant.ofEpochSecond(tSec).atZone(zone).toLocalDate().toString()
                    val tMax = d.optDouble("temperatureHigh") ?: d.optDouble("temperatureMax") ?: continue
                    val tMin = d.optDouble("temperatureLow") ?: d.optDouble("temperatureMin") ?: continue
                    val (cond, _) = WeatherCondition.fromIconSlug(d.optString("icon"))
                    val sunriseIso = d.optLong("sunriseTime")?.let {
                        Instant.ofEpochSecond(it).atZone(zone).toLocalDateTime().format(isoLocalFmt)
                    }.orEmpty()
                    val sunsetIso = d.optLong("sunsetTime")?.let {
                        Instant.ofEpochSecond(it).atZone(zone).toLocalDateTime().format(isoLocalFmt)
                    }.orEmpty()
                    val precipAccumMm = d.optDouble("precipAccumulation")?.times(10.0)
                        ?: ((d.optDouble("precipIntensity") ?: 0.0) * 24.0)
                    add(
                        DailyForecastItem(
                            dateIso = dateIso,
                            weatherCode = cond.toSyntheticWmoCode(),
                            tempMaxC = tMax,
                            tempMinC = tMin,
                            apparentTempMaxC = d.optDouble("apparentTemperatureHigh"),
                            apparentTempMinC = d.optDouble("apparentTemperatureLow"),
                            precipitationProbabilityMax = ((d.optDouble("precipProbability") ?: 0.0) * 100.0)
                                .roundToInt().coerceIn(0, 100),
                            precipitationSumMm = precipAccumMm,
                            windSpeedMaxKmh = (d.optDouble("windSpeed") ?: 0.0) * 3.6,
                            windDirectionDominantDeg = d.optInt("windBearing") ?: 0,
                            uvIndexMax = d.optDouble("uvIndex"),
                            sunriseIso = sunriseIso,
                            sunsetIso = sunsetIso
                        )
                    )
                }
            }
        }

        return WeatherSnapshot(
            cityId = city.id,
            cityName = city.name,
            timezone = zone.id,
            fetchedAtMillis = fetchedAtMillis,
            current = current,
            hourly = hourlyItems,
            daily = dailyItems,
            airQuality = airQuality,
            providerId = WeatherProvider.PIRATE_WEATHER.name
        )
    }
}
