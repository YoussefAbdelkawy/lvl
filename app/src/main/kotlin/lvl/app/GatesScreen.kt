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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import lvl.game.RunContract
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import lvl.core.designsystem.EmptyState
import lvl.core.designsystem.Panel
import lvl.core.designsystem.SectionLabel

@Composable
fun GatesScreen(onHealthCheck: () -> Unit, vm: GatesViewModel = hiltViewModel()) {
    Column(Modifier.fillMaxSize()) {
        EmptyState(
            "Gates",
            "Gates are being built (Phase 2). Your training already powers your hunter.",
            Modifier.weight(1f),
        )
        if (BuildConfig.DEBUG) {
            Panel(Modifier.fillMaxWidth().padding(16.dp)) {
                SectionLabel("Tech checks (debug builds only)")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onHealthCheck, Modifier.fillMaxWidth()) { Text("Health Connect: last 7 days") }
                    var lastRun by rememberSaveable { mutableStateOf<String?>(null) }
                    val game = rememberLauncherForActivityResult(RunContract()) { r ->
                        lastRun = if (r.cleared) "Cleared in ${r.durationMillis / 1000} s (seed ${r.seed})" else "Fell or left the run"
                    }
                    val stats by vm.stats.collectAsStateWithLifecycle()
                    OutlinedButton(
                        onClick = { game.launch(vm.config(System.currentTimeMillis())) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Enter an E-rank Gate") }
                    Text(
                        "STR ${stats[0]} · VIT ${stats[1]} · AGI ${stats[2]} · STA ${stats[3]} · SENSE ${stats[4]}",
                        color = LvlColors.Muted,
                    )
                    lastRun?.let { Text(it, color = LvlColors.Muted) }
                }
            }
        }
    }
}
