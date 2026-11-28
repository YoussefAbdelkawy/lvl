package lvl.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
                }
            }
        }
    }
}
