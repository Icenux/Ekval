package io.github.icenux.ekval.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.icenux.ekval.app
import java.util.concurrent.TimeUnit

/** Synchronizes in the background; WorkManager runs it when there is a network. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val error = applicationContext.app.sync.runNow()
        return if (error == SyncError.NETWORK && runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
    }

    companion object {
        private const val ONCE = "sync-once"
        private const val PERIODIC = "sync-periodic"
        private const val MAX_RETRIES = 3
        private const val PERIOD_HOURS = 6L

        private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** Syncs after [delaySeconds]; a newer request replaces one that has not started yet. */
        fun schedule(context: Context, delaySeconds: Long) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(network)
                .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(ONCE, ExistingWorkPolicy.REPLACE, request)
        }

        /** Keeps a sync every few hours, so that changes from other phones arrive without opening the app. */
        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(
                PERIOD_HOURS,
                TimeUnit.HOURS
            ).setConstraints(network).build()
            WorkManager.getInstance(
                context
            ).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).run {
                cancelUniqueWork(ONCE)
                cancelUniqueWork(PERIODIC)
            }
        }
    }
}
