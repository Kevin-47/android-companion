package com.kevingeorge.androidcompanion

import android.app.Application
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

/**
 * Application entry point initializing Koin DI.
 * Author: kevingeorge
 */
class AndroidCompanionApp : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@AndroidCompanionApp)
            modules(appModule)
        }
    }
}
