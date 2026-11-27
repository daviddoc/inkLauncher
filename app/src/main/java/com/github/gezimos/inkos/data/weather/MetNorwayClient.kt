package com.github.gezimos.inkos.data.weather

import com.github.gezimos.inkos.data.weather.WeatherHttp.optDouble
import com.github.gezimos.inkos.data.weather.WeatherHttp.optString
import com.google.gson.JsonParser
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * MET Norway Locationforecast 2.0 client & parser (keyless, worldwide/Europe).
 */
object MetNorwayClient {

    private val isoLocalFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")

    fun fetchWeatherSnapshot(
        city: SavedCity,
        airQuality: AirQualitySnapshot?
    ): WeatherSnapshot {
        val lat = String.format(Locale.US, "%.4f", city.latitude)
        val lon = String.format(Locale.US, "%.4f", city.longitude)
        val url = "https://api.met.no/weatherapi/locationforecast/2.0/complete?lat=$lat&lon=$lon"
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
        val properties = root.getAsJsonObject("properties")
            ?: throw IllegalArgumentException("Missing MET Norway properties")
        val timeseries = properties.getAsJsonArray("timeseries")
            ?: throw IllegalArgumentException("Missing MET Norway timeseries")
        if (timeseries.size() == 0) {
            throw IllegalArgumentException("Empty MET Norway timeseries")
        }

        val zone = WeatherFormatters.resolveZoneId(city.timezone)
        val hourlyItems = mutableListOf<HourlyForecastItem>()

        data class DayAccum(
            val dateIso: String,
            var minC: Double = Double.POSITIVE_INFINITY,
            var maxC: Double = Double.NEGATIVE_INFINITY,
            var maxProb: Int = 0,
            var sumMm: Double = 0.0,
            var maxWindKmh: Double = 0.0,
            var windDirDeg: Int = 0,
            var maxUv: Double? = null,
            var middayCode: Int? = null,
            var fallbackCode: Int = 0
        )

        val dayMap = LinkedHashMap<String, DayAccum>()
        var current: CurrentWeather? = null

        for (i in 0 until timeseries.size()) {
            val entry = timeseries[i].asJsonObject
            val timeRaw = entry.optString("time") ?: continue
            val localDateTime = runCatching {
                Instant.parse(timeRaw).atZone(zone).toLocalDateTime()
            }.getOrNull() ?: continue

            val localIso = localDateTime.format(isoLocalFmt)
            val dateIso = localIso.substring(0, 10)
            val data = entry.getAsJsonObject("data") ?: continue
            val instantDetails = data.getAsJsonObject("instant")?.getAsJsonObject("details") ?: continue

            val tempC = instantDetails.optDouble("air_temperature") ?: continue
            val humidity = instantDetails.optDouble("relative_humidity")?.roundToInt() ?: 0
            val dewPoint = instantDetails.optDouble("dew_point_temperature")
            val pressure = instantDetails.optDouble("air_pressure_at_sea_level")
            val windMs = instantDetails.optDouble("wind_speed") ?: 0.0
            val windKmh = windMs * 3.6
            val windGustsKmh = instantDetails.optDouble("wind_speed_of_gust")?.times(3.6)
            val windDir = instantDetails.optDouble("wind_from_direction")?.roundToInt() ?: 0
            val clouds = instantDetails.optDouble("cloud_area_fraction")?.roundToInt()
            val uv = instantDetails.optDouble("ultraviolet_index_clear_sky")

            val next1 = data.getAsJsonObject("next_1_hours")
            val next6 = data.getAsJsonObject("next_6_hours")
            val next12 = data.getAsJsonObject("next_12_hours")

            val symbol = next1?.getAsJsonObject("summary")?.optString("symbol_code")
                ?: next6?.getAsJsonObject("summary")?.optString("symbol_code")
                ?: next12?.getAsJsonObject("summary")?.optString("symbol_code")
            val (cond, isDay) = WeatherCondition.fromMetNorwaySymbol(symbol)
            val wmo = cond.toSyntheticWmoCode()

            val next1Details = next1?.getAsJsonObject("details")
            val next6Details = next6?.getAsJsonObject("details")
            val precipMm = next1Details?.optDouble("precipitation_amount")
                ?: next6Details?.optDouble("precipitation_amount")
                ?: 0.0
            val precipProb = next1Details?.optDouble("probability_of_precipitation")?.roundToInt()
                ?: next6Details?.optDouble("probability_of_precipitation")?.roundToInt()
                ?: next12?.getAsJsonObject("details")?.optDouble("probability_of_precipitation")?.roundToInt()
                ?: 0

            val apparentC = computeApparentTempC(tempC, humidity, windKmh)

            if (current == null) {
                current = CurrentWeather(
                    timeIso = localIso,
                    temperatureC = tempC,
                    apparentTemperatureC = apparentC,
                    humidityPercent = humidity,
                    dewPointC = dewPoint,
                    pressureHpa = pressure,
                    windSpeedKmh = windKmh,
                    windGustsKmh = windGustsKmh,
                    windDirectionDeg = windDir,
                    precipitationMm = precipMm,
                    cloudCoverPercent = clouds,
                    visibilityMeters = null,
                    uvIndex = uv,
                    weatherCode = wmo,
                    isDay = isDay
                )
            }

            if (hourlyItems.size < 24) {
                hourlyItems.add(
                    HourlyForecastItem(
                        timeIso = localIso,
                        temperatureC = tempC,
                        apparentTemperatureC = apparentC,
                        precipitationProbability = precipProb,
                        precipitationMm = precipMm,
                        windSpeedKmh = windKmh,
                        windDirectionDeg = windDir,
                        uvIndex = uv,
                        weatherCode = wmo,
                        isDay = isDay
                    )
                )
            }

            val acc = dayMap.getOrPut(dateIso) { DayAccum(dateIso) }
            val stepMin = next6Details?.optDouble("air_temperature_min") ?: tempC
            val stepMax = next6Details?.optDouble("air_temperature_max") ?: tempC
            acc.minC = minOf(acc.minC, tempC, stepMin)
            acc.maxC = maxOf(acc.maxC, tempC, stepMax)
            acc.maxProb = maxOf(acc.maxProb, precipProb)
            if (next1Details != null) {
                acc.sumMm += next1Details.optDouble("precipitation_amount") ?: 0.0
            } else if (next6Details != null && localDateTime.hour % 6 == 0) {
                acc.sumMm += next6Details.optDouble("precipitation_amount") ?: 0.0
            }
            if (windKmh > acc.maxWindKmh) {
                acc.maxWindKmh = windKmh
                acc.windDirDeg = windDir
            }
            if (uv != null) {
                acc.maxUv = maxOf(acc.maxUv ?: 0.0, uv)
            }
            if (localDateTime.hour in 11..15 && acc.middayCode == null) {
                acc.middayCode = wmo
            }
            acc.fallbackCode = wmo
        }

        val resolvedCurrent = current
            ?: throw IllegalArgumentException("No valid entries in MET Norway timeseries")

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
                uvIndexMax = acc.maxUv,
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
            providerId = WeatherProvider.MET_NORWAY.name
        )
    }

    internal fun computeApparentTempC(tempC: Double, humidity: Int, windKmh: Double): Double {
        val windMs = windKmh / 3.6
        val e = (humidity / 100.0) * 6.105 * kotlin.math.exp((17.27 * tempC) / (237.7 + tempC))
        return tempC + 0.33 * e - 0.70 * windMs - 4.00
    }
}
