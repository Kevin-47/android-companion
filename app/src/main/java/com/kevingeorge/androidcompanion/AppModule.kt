package com.kevingeorge.androidcompanion

import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Koin dependency injection module for android-companion.
 * Author: kevingeorge
 */
val appModule = module {
    single { CompanionPreferencesStore(androidContext()) }
    single { CompanionRepository(get()) }
    factory { NsdDiscoveryManager(androidContext()) }
    viewModel { MainViewModel(get()) }
}
