package com.github.gezimos.inkos

import android.app.Application
import android.content.Context
import android.graphics.Typeface
import android.util.Log
import com.github.gezimos.common.CrashHandler
import com.github.gezimos.inkos.data.Prefs

class inkOS : Application() {
    private lateinit var prefs: Prefs

    override fun onCreate() {
        super.onCreate()

        Thread.setDefaultUncaughtExceptionHandler(CrashHandler(applicationContext))

        // Initialize prefs here
        prefs = Prefs(applicationContext)

        setCustomFont(applicationContext)

        // Schedule or cancel periodic silent Weather & Bookmarks sync
        com.github.gezimos.inkos.helper.sync.BackgroundSyncScheduler.scheduleOrCancel(applicationContext, prefs)

        // Log app launch
        CrashHandler.logUserAction("App Launched")
    }


    private fun setCustomFont(context: Context) {
        // Load the custom font from resources
        val customFont = prefs.fontFamily.getFont(context)

        // Apply the custom font to different font families
        if (customFont != null) {
            TypefaceUtil.setDefaultFont("DEFAULT", customFont)
            TypefaceUtil.setDefaultFont("MONOSPACE", customFont)
            TypefaceUtil.setDefaultFont("SERIF", customFont)
            TypefaceUtil.setDefaultFont("SANS_SERIF", customFont)
        }
    }
}

object TypefaceUtil {

    fun setDefaultFont(staticTypefaceFieldName: String, fontAssetName: Typeface) {
        Log.d("setDefaultFont", "$staticTypefaceFieldName | $fontAssetName")
        try {
            val staticField = Typeface::class.java.getDeclaredField(staticTypefaceFieldName)
            staticField.isAccessible = true
            staticField.set(null, fontAssetName)
        } catch (e: Exception) {
            Log.w("setDefaultFont", "Could not override $staticTypefaceFieldName", e)
        }
    }
}
