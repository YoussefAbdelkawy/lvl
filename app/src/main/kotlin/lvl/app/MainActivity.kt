package lvl.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch
import lvl.core.data.SettingsRepository
import lvl.core.designsystem.LvlTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var settings: SettingsRepository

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
}
