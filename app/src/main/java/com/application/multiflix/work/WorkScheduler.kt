package com.application.multiflix.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.application.multiflix.MultiFlixApp
import com.application.multiflix.data.source.ConfigValidationException
import java.util.concurrent.TimeUnit

class CatalogRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as? MultiFlixApp)?.container ?: return Result.success()
        var retry = false

        val remoteUrl = container.sourceRepository.remoteState.value.url
        if (remoteUrl.isNotBlank()) {
            try {
                container.sourceRepository.refreshRemoteConfig()
            } catch (e: ConfigValidationException) {
                // Keep the last known good configuration; an invalid manifest is not retried.
            } catch (_: Exception) {
                retry = true
            }
        }

        val profile = container.sourceRepository.activeProfile()
        if (profile != null) {
            try {
                container.sourceRepository.testProfile(profile.id)
            } catch (_: Exception) {
                retry = true
            }
        }

        // Warm the home cache for a fresh first screen and offline browsing. Failures are
        // already reflected in health state.
        runCatching { container.contentRepository.refreshHome() }
        runCatching {
            container.database.cacheDao().deleteOlderThan(System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000)
        }
        return if (retry) Result.retry() else Result.success()
    }
}

object WorkScheduler {
    private const val UNIQUE_NAME = "multiflix-catalog-refresh"

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<CatalogRefreshWorker>(1, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(UNIQUE_NAME)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UNIQUE_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
