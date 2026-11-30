package lvl.app.debug

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.Panel
import lvl.core.designsystem.SectionLabel
import lvl.core.health.HealthAvailability
import lvl.core.health.HealthReader
import lvl.core.health.HealthWeek
import javax.inject.Inject

sealed interface HealthDebugState {
    data object Loading : HealthDebugState
    data class Unavailable(val reason: String) : HealthDebugState
    data object NeedsPermission : HealthDebugState
    data class Loaded(val week: HealthWeek, val granted: Int) : HealthDebugState
    data class Failed(val message: String) : HealthDebugState
}

@HiltViewModel
class HealthDebugViewModel @Inject constructor(val reader: HealthReader) : ViewModel() {
    private val _state = MutableStateFlow<HealthDebugState>(HealthDebugState.Loading)
    val state = _state.asStateFlow()

    fun refresh() = viewModelScope.launch {
        _state.value = when (reader.availability()) {
            HealthAvailability.NotSupported -> HealthDebugState.Unavailable("Health Connect is not available on this phone.")
            HealthAvailability.NeedsUpdate -> HealthDebugState.Unavailable("Update Health Connect from the Play Store, then come back.")
            HealthAvailability.Available -> runCatching {
                val granted = reader.grantedPermissions().intersect(reader.permissions)
                if (granted.isEmpty()) HealthDebugState.NeedsPermission
                else HealthDebugState.Loaded(reader.readDays(7), granted.size)
            }.getOrElse { HealthDebugState.Failed(it.message ?: it.toString()) }
        }
    }
}

@Composable
fun HealthDebugScreen(vm: HealthDebugViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        vm.refresh()
        lvl.app.sync.HealthSyncWorker.schedule(context) // pull the new data into stats right away
    }
    LaunchedEffect(Unit) { vm.refresh() }

    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Health Connect check", style = MaterialTheme.typography.headlineSmall) }
        when (val s = state) {
            HealthDebugState.Loading -> item { Text("Reading…", color = LvlColors.Muted) }
            is HealthDebugState.Unavailable -> item { Text(s.reason, color = LvlColors.Muted) }
            is HealthDebugState.Failed -> item { Text("Read failed: ${s.message}", color = LvlColors.Red) }
            HealthDebugState.NeedsPermission -> item {
                Panel {
                    Text("lvl reads steps, workouts and heart rate to feed your STA stat. The data stays on this phone.")
                    Button(onClick = { launcher.launch(vm.reader.permissions) }) { Text("Allow Health Connect") }
                }
            }
            is HealthDebugState.Loaded -> {
                val w = s.week
                item {
                    Text(
                        "${s.granted} of ${vm.reader.permissions.size} permissions granted · sources: " +
                            w.sources.ifEmpty { setOf("none yet") }.joinToString(),
                        color = LvlColors.Muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (s.granted < vm.reader.permissions.size) item {
                    Button(onClick = { launcher.launch(vm.reader.permissions) }) { Text("Grant the rest") }
                }
                item { SectionLabel("Steps, last 7 days") }
                items(w.steps) { Text("${it.date}: ${it.steps} steps") }
                item { SectionLabel("Exercise sessions") }
                if (w.sessions.isEmpty()) item { Text("None", color = LvlColors.Muted) }
                items(w.sessions) { Text("${it.start}: ${it.title ?: "type ${it.exerciseType}"}, ${it.minutes} min (${it.source})") }
                item { SectionLabel("Heart rate") }
                if (w.heartRate.isEmpty()) item { Text("None", color = LvlColors.Muted) }
                items(w.heartRate) { Text("${it.date}: avg ${it.avgBpm}, max ${it.maxBpm} bpm (${it.samples} samples)") }
            }
        }
    }
}
