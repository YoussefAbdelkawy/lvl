package lvl.feature.session

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import lvl.core.data.ActiveSession
import lvl.core.data.ExerciseRepository
import lvl.core.data.SessionRepository
import lvl.core.data.SettingsRepository
import lvl.core.model.Exercise
import lvl.core.model.WeightUnit

/**
 * Mirrors the open workout in one ongoing notification: progress, the next set, the rest countdown and a
 * "Set done" button that works from the lock screen. It is driven only by the database, so whatever changes
 * the workout (the screen, the button, a restart after the app was killed) the notification follows.
 */
@Singleton
class SessionNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessions: SessionRepository,
    private val exercises: ExerciseRepository,
    private val settings: SettingsRepository,
) {
    fun start(scope: CoroutineScope) {
        createChannels()
        scope.launch {
            combine(sessions.observeActive(), exercises.observeAll(), settings.settings) { s, ex, st ->
                Triple(s, ex.associateBy { it.id }, st.unit)
            }.distinctUntilChanged().collect { (s, ex, unit) -> show(s, ex, unit) }
        }
    }

    private fun show(session: ActiveSession?, byId: Map<String, Exercise>, unit: WeightUnit) {
        val nm = NotificationManagerCompat.from(context)
        if (session == null) {
            nm.cancel(ONGOING_ID)
            scheduleRestEnd(null)
            return
        }
        scheduleRestEnd(session.workout.restEndsAt)
        if (!canNotify()) return
        val next = session.sets.firstOrNull { !it.done }
        val done = session.sets.count { it.done }
        val nextText = next?.let { s ->
            val ex = byId[s.exerciseId]
            "Next: ${ex?.name ?: "set"} · ${valueText(s, ex?.tracking ?: lvl.core.model.Tracking.WEIGHT_REPS, unit)}"
        } ?: "All sets done. Finish when ready."
        val restEnds = session.workout.restEndsAt?.takeIf { it > System.currentTimeMillis() }
        val b = NotificationCompat.Builder(context, CHANNEL_SESSION)
            .setSmallIcon(R.drawable.ic_stat_lvl)
            .setContentTitle(if (restEnds != null) "Rest · ${session.workout.name}" else "${session.workout.name} · $done of ${session.sets.size}")
            .setContentText(nextText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp())
        if (restEnds != null) b.setUsesChronometer(true).setChronometerCountDown(true).setWhen(restEnds).setShowWhen(true)
        if (next != null) b.addAction(0, "Set done", broadcast(SetDoneReceiver::class.java, 1))
        @Suppress("MissingPermission") // checked in canNotify()
        nm.notify(ONGOING_ID, b.build())
    }

    /** Buzzes when the rest ends, even with the screen off. Exact when the user allowed it, else within a few seconds. */
    private fun scheduleRestEnd(at: Long?) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = broadcast(RestEndReceiver::class.java, 2)
        am.cancel(pi)
        if (at == null || at <= System.currentTimeMillis()) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setWindow(AlarmManager.RTC_WAKEUP, at, 5_000, pi)
        }
    }

    internal fun restOver(nextText: String?) {
        if (!canNotify()) return
        val n = NotificationCompat.Builder(context, CHANNEL_REST_DONE)
            .setSmallIcon(R.drawable.ic_stat_lvl)
            .setContentTitle("Rest over")
            .setContentText(nextText ?: "Time for the next set")
            .setAutoCancel(true)
            .setTimeoutAfter(30_000)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp())
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(REST_DONE_ID, n)
    }

    private fun canNotify() = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, 0,
        context.packageManager.getLaunchIntentForPackage(context.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun broadcast(cls: Class<*>, code: Int): PendingIntent = PendingIntent.getBroadcast(
        context, code, Intent(context, cls), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun createChannels() {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SESSION, "Workout in progress", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows the next set and rest timer, with a Set done button"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REST_DONE, "Rest over", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Buzzes when your rest is up"
                enableVibration(true)
            },
        )
    }

    companion object {
        const val CHANNEL_SESSION = "session"
        const val CHANNEL_REST_DONE = "rest_done"
        const val ONGOING_ID = 1
        const val REST_DONE_ID = 2
    }
}
