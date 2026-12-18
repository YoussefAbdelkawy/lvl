package lvl.app.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import lvl.core.data.HunterRepository
import lvl.core.health.HealthAvailability
import lvl.core.health.HealthReader

/**
 * Copies the last week of Health Connect activity into the event log, so STA can be recomputed later even after
 * Health Connect has dropped old data. Does nothing without Health Connect or its permissions.
 */
class HealthSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun health(): HealthReader
        fun hunter(): HunterRepository
    }

    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, Deps::class.java)
        val health = deps.health()
        if (health.availability() != HealthAvailability.Available) return Result.success()
        if (health.grantedPermissions().intersect(health.permissions).isEmpty()) return Result.success()
        return runCatching { deps.hunter().sync(health.readActivity(DAYS)) }
            .fold({ Result.success() }, { if (runAttemptCount < 3) Result.retry() else Result.failure() })
    }

    companion object {
        // 30 days: Health Connect lets an app read about a month back, and the HRV and resting heart rate baselines need it.
        private const val DAYS = 30L

        /** Every 6 hours, plus once now (e.g. right after the user grants permission). */
        fun schedule(context: Context) {
            val wm = WorkManager.getInstance(context)
            wm.enqueueUniquePeriodicWork(
                "health-sync", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<HealthSyncWorker>(6, TimeUnit.HOURS).build(),
            )
            wm.enqueueUniqueWork("health-sync-now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<HealthSyncWorker>().build())
        }
    }
}
