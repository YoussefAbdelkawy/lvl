package lvl.feature.train

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import lvl.core.data.RoutineRepository
import lvl.core.data.Settings
import lvl.core.data.SettingsRepository
import lvl.core.data.StarterRoutine
import lvl.core.data.StarterRoutines
import lvl.core.designsystem.GlowPanel
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.Panel
import lvl.core.designsystem.SectionLabel
import lvl.core.model.AthleteMode
import lvl.core.model.Routine
import lvl.core.model.RoutineDay

@HiltViewModel
class TrainViewModel @Inject constructor(
    private val routines: RoutineRepository,
    private val settingsRepo: SettingsRepository,
) : ViewModel() {
    val routineList = routines.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val settings = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Settings())

    fun setMode(mode: AthleteMode) = viewModelScope.launch { settingsRepo.setMode(mode) }

    fun newRoutine(onCreated: (Long) -> Unit) = viewModelScope.launch {
        onCreated(routines.save(Routine(name = "New routine", days = listOf(RoutineDay(name = "Day 1", exercises = emptyList())))))
    }

    /** Copies a template so the user can change it freely. The first routine becomes the active one. */
    fun fromTemplate(t: StarterRoutine, onCreated: (Long) -> Unit) = viewModelScope.launch {
        onCreated(routines.save(t.routine.copy(active = routineList.value.none { it.active })))
    }
}

@Composable
fun TrainScreen(
    onOpenRoutine: (Long) -> Unit,
    onDescribe: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpen: (route: String) -> Unit,
    vm: TrainViewModel = hiltViewModel(),
) {
    val routines by vm.routineList.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    var templates by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Train", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                AssistChip(onClick = { picking = true }, label = { Text("Mode: ${settings.mode.label}") })
            }
        }
        item { SectionLabel("Routines") }
        if (routines.isEmpty()) item {
            Text("No routines yet. Start from a classic split or build your own.", color = LvlColors.Muted)
        }
        items(routines, key = { it.id }) { r -> RoutineCard(r) { onOpenRoutine(r.id) } }
        item {
            GlowPanel(Modifier.fillMaxWidth(), onClick = onDescribe) {
                Text("Describe a workout", style = MaterialTheme.typography.titleMedium)
                Text("Say or type what you want to do. You get the exercises and sets as cards.", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { templates = true }, modifier = Modifier.weight(1f)) { Text("From a template") }
                OutlinedButton(onClick = { vm.newRoutine(onOpenRoutine) }, modifier = Modifier.weight(1f)) { Text("New routine") }
            }
        }
        item { SectionLabel("Progress") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Panel(Modifier.weight(1f), onClick = { onOpen(TrainRoutes.HISTORY) }) {
                    Text("History", style = MaterialTheme.typography.titleMedium)
                    Text("Calendar and past workouts", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
                }
                Panel(Modifier.weight(1f), onClick = { onOpen(TrainRoutes.RECORDS) }) {
                    Text("Records", style = MaterialTheme.typography.titleMedium)
                    Text("Best lifts and estimated 1RM", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Panel(Modifier.fillMaxWidth(), onClick = { onOpen(TrainRoutes.BODY) }) {
                Text("Body", style = MaterialTheme.typography.titleMedium)
                Text("Bodyweight and measurements", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        item { SectionLabel("Exercises") }
        item {
            Panel(Modifier.fillMaxWidth(), onClick = onOpenLibrary) {
                Text("Exercise library", style = MaterialTheme.typography.titleMedium)
                Text("Browse by muscle, see what each one trains, add your own.", color = LvlColors.Muted)
            }
        }
        item { SectionLabel("Data") }
        item {
            Panel(Modifier.fillMaxWidth(), onClick = { onOpen(TrainRoutes.DATA) }) {
                Text("Import, export and backup", style = MaterialTheme.typography.titleMedium)
                Text("Bring your Strong or Hevy history, or take everything with you.", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        item { Column(Modifier.padding(bottom = 24.dp)) {} }
    }

    if (picking) ModeDialog(settings.mode, onPick = { vm.setMode(it); picking = false }, onDismiss = { picking = false })
    if (templates) TemplateDialog(
        StarterRoutines.suggestedFor(settings.mode),
        onPick = { t -> templates = false; vm.fromTemplate(t, onOpenRoutine) },
        onDismiss = { templates = false },
    )
}

@Composable
private fun RoutineCard(r: Routine, onClick: () -> Unit) {
    Panel(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(r.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (r.active) Text("ACTIVE", style = MaterialTheme.typography.labelMedium, color = LvlColors.Accent)
        }
        Text(r.days.joinToString(" · ") { it.name }, color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun ModeDialog(current: AthleteMode, onPick: (AthleteMode) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text("Close") } },
        title = { Text("How do you train?") },
        text = {
            Column {
                Text("Changes suggestions and defaults only. Every exercise and routine stays open to you.", color = LvlColors.Muted)
                AthleteMode.entries.forEach { m ->
                    Row(
                        Modifier.fillMaxWidth().selectable(m == current, role = Role.RadioButton) { onPick(m) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = m == current, onClick = null)
                        Column(Modifier.padding(start = 8.dp)) {
                            Text(m.label)
                            Text(m.blurb, style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun TemplateDialog(list: List<StarterRoutine>, onPick: (StarterRoutine) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text("Cancel") } },
        title = { Text("Start from a template") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { it.key }) { t ->
                    Panel(Modifier.fillMaxWidth(), onClick = { onPick(t) }) {
                        Text("${t.routine.name} · ${t.daysPerWeek} days/week", style = MaterialTheme.typography.titleSmall)
                        Text(t.blurb, style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)
                    }
                }
            }
        },
    )
}
