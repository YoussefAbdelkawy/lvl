package lvl.app.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import lvl.core.data.HistoryRepository
import lvl.core.data.SessionRepository
import lvl.core.data.Settings
import lvl.core.data.SettingsRepository

/**
 * The training-day reminder (spec section 13): at most one a day, only on planned training days, at the user's time.
 * Never on a day already trained, never during a workout, no guilt and no countdowns. After 2 are ignored it only
 * comes on Mondays, until the app is opened again.
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun settings(): SettingsRepository
        fun sessions(): SessionRepository
        fun history(): HistoryRepository
    }

    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, Deps::class.java)
        val settings = deps.settings()
        val s = settings.current()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val sessions = deps.sessions()
        val next = sessions.nextDay(today)
        val trainedToday = deps.history().observeWorkouts().first().any {
            java.time.Instant.ofEpochMilli(it.workout.startedAt).atZone(zone).toLocalDate() == today
        }
        val send = shouldRemind(
            s, today,
            pinnedToday = next?.day?.weekdays?.contains(today.dayOfWeek) == true,
            trainedToday = trainedToday,
            workoutOpen = sessions.active() != null,
            unanswered = settings.unansweredReminders(),
        )
        if (send && notify(next?.day?.name)) settings.reminderSent()
        // APPEND_OR_REPLACE: REPLACE would cancel this very run.
        schedule(applicationContext, s, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }

    private fun notify(dayName: String?): Boolean {
        if (ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
        ) return false
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Training-day reminder", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "At most one a day, on the days you plan to train."
            },
        )
        val open = PendingIntent.getActivity(
            applicationContext, 1,
            applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(lvl.feature.session.R.drawable.ic_stat_lvl)
            .setContentTitle(dayName?.let { "Today: $it" } ?: "Training day")
            .setContentText("Ready when you are.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, n)
        return true
    }

    companion object {
        const val CHANNEL = "reminder"
        private const val NOTIFICATION_ID = 7
        private const val WORK = "training-reminder"
        const val IGNORED_LIMIT = 2

        fun shouldRemind(
            s: Settings,
            today: LocalDate,
            pinnedToday: Boolean,
            trainedToday: Boolean,
            workoutOpen: Boolean,
            unanswered: Int,
        ): Boolean = s.onboarded && s.reminderOn && !trainedToday && !workoutOpen &&
            (pinnedToday || today.dayOfWeek in s.trainingDays) &&
            (unanswered < IGNORED_LIMIT || today.dayOfWeek == DayOfWeek.MONDAY)

        /** Time until the next reminder slot, strictly in the future. */
        fun delayUntilNext(now: LocalDateTime, minutes: Int): Duration {
            var at = now.toLocalDate().atStartOfDay().plusMinutes(minutes.toLong())
            if (!at.isAfter(now)) at = at.plusDays(1)
            return Duration.between(now, at)
        }

        /** (Re)plans the next reminder. Called at startup, after a change in Settings, and by the worker itself. */
        fun schedule(context: Context, s: Settings, policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
            val wm = WorkManager.getInstance(context)
            if (!s.reminderOn) {
                wm.cancelUniqueWork(WORK)
                return
            }
            val delay = delayUntilNext(LocalDateTime.now(), s.reminderMinutes)
            wm.enqueueUniqueWork(
                WORK, policy,
                OneTimeWorkRequestBuilder<ReminderWorker>().setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS).build(),
            )
        }
    }
}
