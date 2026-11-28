package lvl.feature.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import lvl.core.data.ActiveSession
import lvl.core.data.ExerciseRepository
import lvl.core.data.SessionRepository
import lvl.core.data.SettingsRepository
import lvl.core.designsystem.GlowPanel
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.Panel
import lvl.core.designsystem.SectionLabel
import lvl.core.designsystem.formatClock
import lvl.core.designsystem.formatNumber
import lvl.core.model.Exercise
import lvl.core.model.SetType
import lvl.core.model.WeightUnit

data class ResultsData(val session: ActiveSession, val exercises: Map<String, Exercise>, val unit: WeightUnit)

@HiltViewModel
class ResultsViewModel @Inject constructor(
    handle: SavedStateHandle,
    sessions: SessionRepository,
    exercises: ExerciseRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val data = MutableStateFlow<ResultsData?>(null)

    init {
        val id: String = checkNotNull(handle["id"])
        viewModelScope.launch {
            val s = sessions.workout(id) ?: return@launch
            data.value = ResultsData(s, exercises.all().associateBy { it.id }, settings.current().unit)
        }
    }
}

/** After a workout. M5 adds stat gains, level-ups, quests and Essence here. */
@Composable
fun ResultsScreen(onDone: () -> Unit, vm: ResultsViewModel = hiltViewModel()) {
    val d by vm.data.collectAsStateWithLifecycle()
    val data = d ?: return
    val w = data.session.workout
    val done = data.session.sets.filter { it.done }
    val volumeKg = done.filter { it.type != SetType.WARMUP }.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }
    val prs = done.filter { it.isPr }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Workout complete", style = MaterialTheme.typography.headlineMedium, color = LvlColors.Accent)
        Text(w.name, style = MaterialTheme.typography.titleMedium)
        GlowPanel(Modifier.fillMaxWidth(), color = if (prs.isEmpty()) LvlColors.Accent else LvlColors.Gold) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Stat("Time", formatClock(((w.endedAt ?: w.startedAt) - w.startedAt) / 1000))
                Stat("Sets", done.count { it.type != SetType.WARMUP }.toString())
                Stat("Volume", "${formatNumber(Math.round(data.unit.fromKg(volumeKg)).toDouble())} ${data.unit.label}")
                Stat("PRs", prs.size.toString())
            }
        }
        if (prs.isNotEmpty()) {
            SectionLabel("Personal records")
            prs.forEach { s ->
                Panel(Modifier.fillMaxWidth()) {
                    Text(data.exercises[s.exerciseId]?.name ?: s.exerciseId, style = MaterialTheme.typography.titleSmall)
                    Text("${formatNumber(data.unit.fromKg(s.weightKg ?: 0.0))} ${data.unit.label} × ${s.reps}", color = LvlColors.Gold)
                }
            }
        }
        Button(onDone, Modifier.fillMaxWidth()) { Text("Done") }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)
    }
}
