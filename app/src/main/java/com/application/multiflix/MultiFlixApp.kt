package com.application.multiflix

import android.app.Application
import com.application.multiflix.di.AppContainer
import com.application.multiflix.i18n.AppStrings
import com.application.multiflix.work.WorkScheduler
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class MultiFlixApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Create the global Compose language state before any composition snapshot exists.
        AppStrings.ensureInitialized()
        container = AppContainer(this)
        // WorkManager startup does disk I/O; keep it off the first-frame path.
        container.applicationScope.launch {
            WorkScheduler.schedule(this@MultiFlixApp)
        }
        // Update check at app start, then again every hour while the app is being used.
        // The popup only appears on the normal menu tabs; Settings has the manual check.
        // Dev build: never check the production GitHub release from the dev app.
        if (!BuildConfig.DEV_BUILD) {
            container.applicationScope.launch {
                delay(4_000)
                while (true) {
                    container.appUpdater.checkForUpdate()
                    delay(60 * 60 * 1000L)
                }
            }
        }
        // Keep the system Watch Next row in line with the app's "recently opened" list.
        container.applicationScope.launch {
            container.libraryRepository.observeRecent().collect { entries ->
                container.watchNextPublisher.syncRecent(entries)
            }
        }
    }
}
