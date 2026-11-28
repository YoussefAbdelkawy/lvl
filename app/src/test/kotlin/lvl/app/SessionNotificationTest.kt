package lvl.app

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import lvl.core.data.ExerciseRepository
import lvl.core.data.RoutineRepository
import lvl.core.data.SessionRepository
import lvl.core.data.StarterRoutines
import lvl.feature.session.SessionNotifier
import lvl.feature.session.SetDoneReceiver
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class SessionNotificationTest {
    @get:Rule val hilt = HiltAndroidRule(this)

    @Inject lateinit var exercises: ExerciseRepository
    @Inject lateinit var routines: RoutineRepository
    @Inject lateinit var sessions: SessionRepository
    @Inject lateinit var notifier: SessionNotifier

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val nm get() = shadowOf(app.getSystemService(NotificationManager::class.java))

    @Before fun setUp() {
        hilt.inject()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        runBlocking {
            exercises.seedCatalogue()
            val t = StarterRoutines.all.first { it.key == "full-body" }.routine
            routines.save(t.copy(active = true, days = t.days.map { it.copy(weekdays = emptySet()) }))
        }
        notifier.start(scope)
    }

    @After fun tearDown() = scope.cancel()

    private fun waitUntil(check: () -> Boolean) {
        val until = System.currentTimeMillis() + 5_000
        while (!check()) {
            check(System.currentTimeMillis() < until) { "timed out" }
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
    }

    @Test
    fun openWorkoutShowsANotificationWhoseSetDoneButtonLogsTheNextSet() {
        runBlocking { sessions.start(sessions.nextDay()) }
        waitUntil { nm.getNotification(SessionNotifier.ONGOING_ID) != null }
        val n = nm.getNotification(SessionNotifier.ONGOING_ID)
        assertThat(n.actions.map { it.title.toString() }).containsExactly("Set done")
        assertThat(n.extras.getCharSequence("android.text").toString()).contains("Barbell Full Squat")

        SetDoneReceiver().onReceive(app, Intent(app, SetDoneReceiver::class.java))
        waitUntil { runBlocking { sessions.active()!!.sets.count { it.done } } == 1 }
        // Rest started, so the notification now counts it down.
        waitUntil { nm.getNotification(SessionNotifier.ONGOING_ID).extras.getCharSequence("android.title").toString().startsWith("Rest") }
    }

    @Test
    fun finishingTheWorkoutRemovesTheNotification() {
        val id = runBlocking { sessions.start(sessions.nextDay()) }
        waitUntil { nm.getNotification(SessionNotifier.ONGOING_ID) != null }
        runBlocking { sessions.logNextSet(); sessions.finish(id) }
        waitUntil { nm.getNotification(SessionNotifier.ONGOING_ID) == null }
    }
}
