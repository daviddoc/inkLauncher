package com.github.gezimos.inkos.data.weather

import com.github.gezimos.inkos.BuildConfig

object WeatherSecrets {

    private const val PLACEHOLDER_SUFFIX = "_DEFAULT_VALUE"

    fun getApiKey(provider: WeatherProvider): String? {
        val raw = when (provider) {
            WeatherProvider.AEMET -> BuildConfig.AEMET_API_KEY
            WeatherProvider.OPEN_WEATHER -> BuildConfig.OPENWEATHER_API_KEY
            WeatherProvider.PIRATE_WEATHER -> BuildConfig.PIRATEWEATHER_API_KEY
            WeatherProvider.OPEN_METEO,
            WeatherProvider.MET_NORWAY,
            WeatherProvider.BRIGHT_SKY -> return null
        }
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.endsWith(PLACEHOLDER_SUFFIX)) return null
        return trimmed
    }

    fun isConfigured(provider: WeatherProvider): Boolean {
        if (!provider.requiresApiKey) return true
        return getApiKey(provider) != null
    }
}
