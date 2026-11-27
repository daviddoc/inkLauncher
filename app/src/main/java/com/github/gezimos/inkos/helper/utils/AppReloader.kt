package com.github.gezimos.inkos.helper.utils

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

object AppReloader {
    fun restartApp(context: Context) {
        val appContext = context.applicationContext
        val packageManager = appContext.packageManager
        val intent = packageManager.getLaunchIntentForPackage(appContext.packageName)
        val componentName = intent?.component ?: return
        val mainIntent = Intent.makeRestartActivityTask(componentName)

        Handler(Looper.getMainLooper()).postDelayed({
            appContext.startActivity(mainIntent)
            Runtime.getRuntime().exit(0)
        }, 500L)
    }
}

