package lvl.feature.train

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import lvl.core.data.ExerciseRepository
import lvl.core.data.HistoryRepository
import lvl.core.data.ProgressPoint
import lvl.core.data.SettingsRepository
import lvl.core.designsystem.ExerciseVideo
import lvl.core.designsystem.LineChart
import lvl.core.designsystem.Panel
import lvl.core.designsystem.formatNumber
import lvl.core.model.WeightUnit
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.SectionLabel
import lvl.core.model.Equipment
import lvl.core.model.Exercise
import lvl.core.model.Muscle
import lvl.core.model.StatFeed
import lvl.core.model.Tracking

@HiltViewModel
class ExerciseDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: ExerciseRepository,
    history: HistoryRepository,
    settings: SettingsRepository,
) : ViewModel() {
    private val id: String = handle["id"] ?: "new"
    val exercise = MutableStateFlow<Exercise?>(null)
    val progress = history.observeWorkouts().map { HistoryRepository.progress(it, id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val unit = settings.settings.map { it.unit }.stateIn(viewModelScope, SharingStarted.Eagerly, WeightUnit.KG)

    init {
        viewModelScope.launch {
            exercise.value = if (id == "new") {
                Exercise("", "", Equipment.BARBELL, emptyList(), emptyList(), Tracking.WEIGHT_REPS, StatFeed.STRENGTH, custom = true)
            } else repo.get(id)
        }
    }

    fun edit(change: (Exercise) -> Exercise) { exercise.value = exercise.value?.let(change) }

    fun canSave(e: Exercise) = e.name.isNotBlank() && e.primary.isNotEmpty()

    fun save(onSaved: () -> Unit) = viewModelScope.launch {
        exercise.value?.takeIf(::canSave)?.let { repo.saveCustom(it.copy(name = it.name.trim())) }
        onSaved()
    }
}

/** Built-in exercises are read-only; custom ones (and new ones) are an editable form. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseDetailScreen(onDone: () -> Unit, vm: ExerciseDetailViewModel = hiltViewModel()) {
    val e by vm.exercise.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val unit by vm.unit.collectAsStateWithLifecycle()
    val ex = e ?: return
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!ex.custom) {
            Text(ex.name, style = MaterialTheme.typography.headlineSmall)
            Text("Feeds ${ex.feeds.label} · ${ex.equipment.label}", color = LvlColors.Accent)
            ExerciseVideo(ex.id, ex.name, Modifier.fillMaxWidth())
            Text("Main: " + ex.primary.joinToString { it.label })
            if (ex.secondary.isNotEmpty()) Text("Also: " + ex.secondary.joinToString { it.label }, color = LvlColors.Muted)
            if (ex.description.isNotBlank()) Text(ex.description)
            ProgressSection(progress, unit)
            ex.instructions.forEachIndexed { i, step -> Text("${i + 1}. $step", style = MaterialTheme.typography.bodyMedium) }
            return@Column
        }
        Text(if (ex.id.isBlank()) "New exercise" else "Edit exercise", style = MaterialTheme.typography.headlineSmall)
        ProgressSection(progress, unit)
        OutlinedTextField(ex.name, { v -> vm.edit { it.copy(name = v) } }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        SectionLabel("Equipment")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Equipment.entries.forEach { q -> FilterChip(ex.equipment == q, { vm.edit { it.copy(equipment = q) } }, { Text(q.label) }) }
        }
        SectionLabel("Main muscles")
        MuscleChips(ex.primary) { m -> vm.edit { it.copy(primary = it.primary.toggle(m), secondary = it.secondary - m) } }
        SectionLabel("Supporting muscles")
        MuscleChips(ex.secondary) { m -> vm.edit { it.copy(secondary = it.secondary.toggle(m), primary = it.primary - m) } }
        SectionLabel("Logged as")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            mapOf(Tracking.WEIGHT_REPS to "Weight × reps", Tracking.REPS to "Reps", Tracking.TIME to "Time", Tracking.DISTANCE to "Distance", Tracking.CARDIO to "Cardio")
                .forEach { (t, label) -> FilterChip(ex.tracking == t, { vm.edit { it.copy(tracking = t) } }, { Text(label) }) }
        }
        SectionLabel("Feeds")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatFeed.entries.forEach { f -> FilterChip(ex.feeds == f, { vm.edit { it.copy(feeds = f) } }, { Text(f.label) }) }
        }
        Button(
            onClick = { vm.save(onDone) },
            enabled = vm.canSave(ex),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Save") }
        if (!vm.canSave(ex)) Text("Give it a name and at least one main muscle.", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
    }
}

private fun List<Muscle>.toggle(m: Muscle) = if (m in this) this - m else this + m

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MuscleChips(selected: List<Muscle>, onToggle: (Muscle) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Muscle.entries.forEach { m -> FilterChip(m in selected, { onToggle(m) }, { Text(m.label) }) }
    }
}

@Composable
private fun ProgressSection(points: List<ProgressPoint>, unit: WeightUnit) {
    if (points.isEmpty()) return
    val best = points.maxBy { it.bestE1rm }
    SectionLabel("Estimated 1RM")
    Panel(Modifier.fillMaxWidth()) {
        Text(
            "Best ${formatNumber(Math.round(unit.fromKg(best.bestE1rm) * 10) / 10.0)} ${unit.label} " +
                "(${formatNumber(unit.fromKg(best.topWeightKg))} × ${best.topReps})",
            color = LvlColors.Gold,
        )
        LineChart(
            points = points.map { it.at.toDouble() to unit.fromKg(it.bestE1rm) },
            label = { "${formatNumber(Math.round(it * 10) / 10.0)} ${unit.label}" },
            describe = "Estimated 1RM over ${points.size} workouts, from " +
                "${formatNumber(Math.round(unit.fromKg(points.first().bestE1rm)).toDouble())} to " +
                "${formatNumber(Math.round(unit.fromKg(points.last().bestE1rm)).toDouble())} ${unit.label}",
        )
    }
}
