package com.theodoipin.app

import android.app.Application
import com.theodoipin.app.di.AppContainer

/**
 * Application entry point holding the manual dependency container.
 */
class TheoDoiPinApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(applicationContext)
    }
}
