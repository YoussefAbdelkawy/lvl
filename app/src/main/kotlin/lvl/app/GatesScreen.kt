package lvl.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import lvl.core.designsystem.LvlColors
import lvl.game.RunConfig
import lvl.game.RunContract
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import lvl.core.designsystem.EmptyState
import lvl.core.designsystem.Panel
import lvl.core.designsystem.SectionLabel

@Composable
fun GatesScreen(onHealthCheck: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        EmptyState(
            "Gates",
            "Dungeon runs arrive in Phase 2. Your training is already powering your hunter.",
            Modifier.weight(1f),
        )
        if (BuildConfig.DEBUG) {
            Panel(Modifier.fillMaxWidth().padding(16.dp)) {
                SectionLabel("Tech checks (debug builds only)")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onHealthCheck, Modifier.fillMaxWidth()) { Text("Health Connect: last 7 days") }
                    var lastRun by rememberSaveable { mutableStateOf<String?>(null) }
                    val game = rememberLauncherForActivityResult(RunContract()) { r ->
                        lastRun = if (r.cleared) "Cleared in ${r.durationMillis / 1000.0} s (seed ${r.seed})" else "Left the run"
                    }
                    OutlinedButton(
                        onClick = { game.launch(RunConfig(System.currentTimeMillis(), 1, 1, 1, 1, 1)) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Gate prototype: walk to the portal") }
                    lastRun?.let { Text(it, color = LvlColors.Muted) }
                }
            }
        }
    }
}
