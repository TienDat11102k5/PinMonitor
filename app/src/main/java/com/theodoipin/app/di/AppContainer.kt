package com.theodoipin.app.di

import android.content.Context
import com.theodoipin.app.alert.AlertCheckCoordinator
import com.theodoipin.app.alert.AlertNotifier
import com.theodoipin.app.data.local.db.PinDatabase
import com.theodoipin.app.data.local.prefs.LanguageManager
import com.theodoipin.app.data.local.prefs.UserPreferencesRepository
import com.theodoipin.app.data.repository.AppUsageDrainRepository
import com.theodoipin.app.data.repository.BatteryTrackingRepository
import com.theodoipin.app.data.system.AppInfoResolver
import com.theodoipin.app.data.system.BatteryReader
import com.theodoipin.app.data.system.UsageEventsReader
import com.theodoipin.app.service.TrackingCoordinator

/**
 * Manual dependency container avoiding heavyweight reflection/DI libraries.
 */
class AppContainer(appContext: Context) {
    val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }

    val languageManager: LanguageManager by lazy {
        LanguageManager()
    }

    val pinDatabase: PinDatabase by lazy {
        PinDatabase.create(appContext)
    }

    val batteryReader: BatteryReader by lazy {
        BatteryReader(appContext)
    }

    val usageEventsReader: UsageEventsReader by lazy {
        UsageEventsReader(appContext)
    }

    val appInfoResolver: AppInfoResolver by lazy {
        AppInfoResolver(appContext)
    }

    val alertNotifier: AlertNotifier by lazy {
        AlertNotifier(appContext, appInfoResolver)
    }

    val alertCheckCoordinator: AlertCheckCoordinator by lazy {
        AlertCheckCoordinator(
            db = pinDatabase,
            prefsRepository = userPreferencesRepository,
            alertNotifier = alertNotifier
        )
    }

    val batteryTrackingRepository: BatteryTrackingRepository by lazy {
        BatteryTrackingRepository(pinDatabase)
    }

    val appUsageDrainRepository: AppUsageDrainRepository by lazy {
        AppUsageDrainRepository(
            db = pinDatabase,
            prefsRepository = userPreferencesRepository,
            usageEventsReader = usageEventsReader,
            batteryReader = batteryReader
        )
    }

    val trackingCoordinator: TrackingCoordinator by lazy {
        TrackingCoordinator(
            appContext = appContext,
            prefsRepository = userPreferencesRepository,
            batteryReader = batteryReader,
            repository = batteryTrackingRepository,
            appUsageDrainRepository = appUsageDrainRepository,
            alertCheckCoordinator = alertCheckCoordinator
        )
    }
}
