package lvl.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import lvl.core.data.ExerciseRepository
import lvl.app.sync.HealthSyncWorker
import lvl.app.sync.ReminderWorker
import lvl.core.data.SettingsRepository
import lvl.feature.session.SessionNotifier

@HiltAndroidApp
class LvlApplication : Application() {
    @Inject lateinit var exercises: ExerciseRepository
    @Inject lateinit var sessionNotifier: SessionNotifier
    @Inject lateinit var settings: SettingsRepository

    /** Work that outlives any screen. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // Off the main thread: a no-op unless the bundled catalogue changed.
        appScope.launch(Dispatchers.IO) { exercises.seedCatalogue() }
        sessionNotifier.start(appScope)
        HealthSyncWorker.schedule(this)
        appScope.launch { ReminderWorker.schedule(this@LvlApplication, settings.current()) }
    }
}
