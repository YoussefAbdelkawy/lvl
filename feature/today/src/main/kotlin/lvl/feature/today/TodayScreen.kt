package lvl.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import lvl.core.data.ActiveSession
import lvl.core.data.ExerciseRepository
import lvl.core.data.NextDay
import lvl.core.data.RoutineRepository
import lvl.core.data.SessionRepository
import lvl.core.designsystem.GlowPanel
import lvl.core.designsystem.LvlColors
import lvl.core.model.Exercise

data class TodayState(
    val loading: Boolean = true,
    val active: ActiveSession? = null,
    val next: NextDay? = null,
    val exercises: Map<String, Exercise> = emptyMap(),
)

@HiltViewModel
class TodayViewModel @Inject constructor(
    private val sessions: SessionRepository,
    routines: RoutineRepository,
    exercises: ExerciseRepository,
) : ViewModel() {
    val state = combine(sessions.observeActive(), routines.observeAll(), sessions.observeHistory(), exercises.observeAll()) { active, _, _, ex ->
        TodayState(false, active, if (active == null) sessions.nextDay() else null, ex.associateBy { it.id })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState())

    fun start(next: NextDay?, onStarted: () -> Unit) = viewModelScope.launch { sessions.start(next); onStarted() }

    fun didItAsPlanned(next: NextDay, onLogged: (String) -> Unit) = viewModelScope.launch { onLogged(sessions.logAsPlanned(next)) }
}

@Composable
fun TodayScreen(
    onOpenSession: () -> Unit,
    onOpenResults: (String) -> Unit,
    onOpenTrain: () -> Unit,
    vm: TodayViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    if (s.loading) return
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Today", style = MaterialTheme.typography.headlineMedium)
        val active = s.active
        val next = s.next
        when {
            active != null -> GlowPanel(Modifier.fillMaxWidth()) {
                Text("Workout in progress", style = MaterialTheme.typography.labelMedium, color = LvlColors.Accent)
                Text(active.workout.name, style = MaterialTheme.typography.headlineSmall)
                Text("${active.sets.count { it.done }} of ${active.sets.size} sets done", color = LvlColors.Muted)
                Button(onOpenSession, Modifier.fillMaxWidth()) { Text("Resume") }
            }
            next != null -> GlowPanel(Modifier.fillMaxWidth()) {
                Text(next.routine.name.uppercase(), style = MaterialTheme.typography.labelMedium, color = LvlColors.Accent)
                Text(next.day.name, style = MaterialTheme.typography.headlineSmall)
                Text(
                    next.day.exercises.joinToString(" · ") { s.exercises[it.exerciseId]?.name ?: "" }.ifBlank { "No exercises yet" },
                    color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall,
                )
                Button({ vm.start(next, onOpenSession) }, Modifier.fillMaxWidth()) { Text("Start") }
                if (next.day.exercises.isNotEmpty()) {
                    TextButton({ vm.didItAsPlanned(next, onOpenResults) }, Modifier.fillMaxWidth()) { Text("Already did it as planned") }
                }
            }
            else -> GlowPanel(Modifier.fillMaxWidth()) {
                Text("No routine yet", style = MaterialTheme.typography.headlineSmall)
                Text("Pick a classic split in Train, or just start and add exercises as you go.", color = LvlColors.Muted)
                Button({ vm.start(null, onOpenSession) }, Modifier.fillMaxWidth()) { Text("Start empty workout") }
                OutlinedButton(onOpenTrain, Modifier.fillMaxWidth()) { Text("Choose a routine") }
            }
        }
    }
}
