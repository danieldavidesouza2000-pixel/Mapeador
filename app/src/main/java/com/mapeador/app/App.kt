package com.mapeador.app

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            CrashLog.write(this, "CRASH", e)
            prev?.uncaughtException(t, e)
        }
    }
}
