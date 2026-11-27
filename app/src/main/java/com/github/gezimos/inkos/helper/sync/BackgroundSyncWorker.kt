package com.github.gezimos.inkos.helper.sync

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.github.gezimos.inkos.data.Prefs
import com.github.gezimos.inkos.data.bookmarks.BookmarksRepository
import com.github.gezimos.inkos.data.bookmarks.DashboardBookmarksParser
import com.github.gezimos.inkos.data.weather.WeatherRepository
import java.util.concurrent.TimeUnit

/**
 * Silent WorkManager worker that periodically refreshes local Weather and Bookmarks caches
 * when connectivity is available so Home, Weather, and App Drawer search have instant fresh data.
 */
class BackgroundSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val prefs = Prefs(context)

        // 1. Refresh Weather for active city + up to 4 stale saved cities
        try {
            val weatherRepo = WeatherRepository(context)
            val provider = weatherRepo.getProvider()
            val savedCities = weatherRepo.getSavedCities()
            if (savedCities.isNotEmpty() && weatherRepo.isProviderConfigured(provider)) {
                val activeCity = weatherRepo.getActiveCity()
                val orderedCities = buildList {
                    if (activeCity != null) add(activeCity)
                    savedCities.forEach { city ->
                        if (city.id != activeCity?.id) add(city)
                    }
                }.take(MAX_WEATHER_CITIES_PER_RUN)

                var anyUpdated = false
                for (city in orderedCities) {
                    val cached = weatherRepo.loadCachedSnapshot(city.id, provider)
                    val isActive = city.id == activeCity?.id
                    if (isActive || weatherRepo.isStale(cached)) {
                        val result = weatherRepo.refreshCity(city, provider)
                        if (result.isSuccess) {
                            anyUpdated = true
                        }
                    }
                }
                if (anyUpdated) {
                    prefs.weatherLastSyncAt = System.currentTimeMillis()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Silent weather sync skipped: ${e.message}")
        }

        // 2. Refresh Bookmarks from configured remote URL
        try {
            val url = prefs.bookmarksUrl.trim()
            if (url.isNotEmpty() && DashboardBookmarksParser.isSafeWebUrl(url)) {
                val bookmarksRepo = BookmarksRepository(context)
                val doc = bookmarksRepo.syncFromUrl(url)
                prefs.bookmarksLastSyncAt = System.currentTimeMillis()
                if (doc.savedAt.isNotBlank()) {
                    prefs.bookmarksSavedAt = doc.savedAt
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Silent bookmarks sync skipped: ${e.message}")
        }

        return Result.success()
    }

    companion object {
        private const val TAG = "BackgroundSyncWorker"
        private const val MAX_WEATHER_CITIES_PER_RUN = 5
    }
}

object BackgroundSyncScheduler {
    private const val PERIODIC_WORK_NAME = "inkos_silent_background_sync"
    private const val ONE_TIME_WORK_NAME = "inkos_silent_background_sync_now"

    fun scheduleOrCancel(context: Context, prefs: Prefs = Prefs(context.applicationContext)) {
        try {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (!prefs.backgroundSyncEnabled) {
                wm.cancelUniqueWork(PERIODIC_WORK_NAME)
                return
            }

            val intervalMinutes = prefs.backgroundSyncIntervalMinutes.toLong().coerceAtLeast(15L)
            val networkType = if (prefs.backgroundSyncWifiOnly) {
                NetworkType.UNMETERED
            } else {
                NetworkType.CONNECTED
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(networkType)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<BackgroundSyncWorker>(
                intervalMinutes,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

            wm.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        } catch (e: Exception) {
            Log.w("BackgroundSyncScheduler", "Failed to schedule sync: ${e.message}")
        }
    }

    fun triggerImmediateSync(context: Context, prefs: Prefs = Prefs(context.applicationContext)) {
        try {
            val wm = WorkManager.getInstance(context.applicationContext)
            val networkType = if (prefs.backgroundSyncWifiOnly) {
                NetworkType.UNMETERED
            } else {
                NetworkType.CONNECTED
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(networkType)
                .build()

            val request = OneTimeWorkRequestBuilder<BackgroundSyncWorker>()
                .setConstraints(constraints)
                .build()

            wm.enqueueUniqueWork(
                ONE_TIME_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        } catch (e: Exception) {
            Log.w("BackgroundSyncScheduler", "Failed to trigger immediate sync: ${e.message}")
        }
    }
}
