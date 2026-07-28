package com.tungnk123.dynamicwallpaper

import android.app.Application
import timber.log.Timber

class DynamicWallpaperApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
    }
}
