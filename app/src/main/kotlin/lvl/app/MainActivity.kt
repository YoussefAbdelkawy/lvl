package lvl.app

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import lvl.app.sync.HealthSync
import lvl.core.data.HunterRepository
import lvl.core.health.HealthReader
import lvl.core.data.SettingsRepository
import lvl.core.designsystem.LvlTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var health: HealthReader
    @Inject lateinit var hunter: HunterRepository

    override fun onStart() {
        super.onStart()
        // Read Health Connect while the app is in front: background reads need a permission most phones don't grant,
        // so a background-only sync left stats without health data. At most every 10 minutes.
        val now = SystemClock.elapsedRealtime()
        if (lastHealthSync == 0L || now - lastHealthSync > HEALTH_SYNC_EVERY_MS) {
            lastHealthSync = now
            lifecycleScope.launch(Dispatchers.IO) { HealthSync.run(health, hunter) }
        }
    }

    override fun onResume() {
        super.onResume()
        // Opening the app answers any reminder: they go back to daily.
        lifecycleScope.launch { settings.appOpened() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { LvlTheme { LvlApp() } }
    }

    private companion object {
        const val HEALTH_SYNC_EVERY_MS = 10 * 60 * 1000L
        var lastHealthSync = 0L
    }
}
