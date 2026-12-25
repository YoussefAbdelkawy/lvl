package lvl.feature.train

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.DayOfWeek
import java.time.format.TextStyle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import lvl.core.designsystem.ExercisePreviewDialog
import lvl.core.designsystem.ExerciseThumb
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.formatNumber
import lvl.core.designsystem.Panel
import lvl.core.designsystem.SectionLabel
import lvl.core.model.Exercise
import lvl.core.model.PlannedExercise
import lvl.core.model.PlannedSet
import lvl.core.model.RoutineDay
import lvl.core.model.SetType
import lvl.core.model.Tracking
import lvl.core.model.WeightUnit
import lvl.feature.train.RoutineEdits.addSet
import lvl.feature.train.RoutineEdits.editDay
import lvl.feature.train.RoutineEdits.editExercise
import lvl.feature.train.RoutineEdits.move
import lvl.feature.train.RoutineEdits.next
import lvl.feature.train.RoutineEdits.toggleSuperset
import lvl.feature.train.RoutineEdits.toggleWeekday

@Composable
fun RoutineEditorScreen(
    pickedExercise: StateFlow<String?>,
    onPickExercise: () -> Unit,
    onPickConsumed: () -> Unit,
    described: StateFlow<String?>,
    onDescribe: () -> Unit,
    onDescribedConsumed: () -> Unit,
    onDone: () -> Unit,
    vm: RoutineEditorViewModel = hiltViewModel(),
) {
    val routine by vm.routine.collectAsStateWithLifecycle()
    val byId by vm.exerciseById.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val picked by pickedExercise.collectAsStateWithLifecycle()
    var targetDay by rememberSaveable { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(picked, routine != null) {
        val id = picked ?: return@LaunchedEffect
        if (routine == null) return@LaunchedEffect
        vm.addExercise(targetDay, id)
        onPickConsumed()
    }

    val planned by described.collectAsStateWithLifecycle()
    LaunchedEffect(planned, routine != null) {
        val json = planned ?: return@LaunchedEffect
        if (routine == null) return@LaunchedEffect
        vm.addPlanned(targetDay, Json.decodeFromString(ListSerializer(PlannedExercise.serializer()), json))
        onDescribedConsumed()
    }

    val r = routine ?: return
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            OutlinedTextField(
                r.name, { v -> vm.edit { it.copy(name = v) } },
                label = { Text("Routine name") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (r.active) Text("Active routine", color = LvlColors.Accent, modifier = Modifier.weight(1f))
                else {
                    OutlinedButton(onClick = { vm.makeActive() }, modifier = Modifier.weight(1f)) { Text("Make active") }
                }
                TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = LvlColors.Red) }
            }
        }
        itemsIndexed(r.days, key = { i, _ -> "day$i" }) { dayIndex, day ->
            DayEditor(
                day = day,
                canMoveUp = dayIndex > 0,
                canMoveDown = dayIndex < r.days.lastIndex,
                byId = byId,
                unit = settings.unit,
                onEdit = { f -> vm.edit { it.editDay(dayIndex, f) } },
                onMove = { by -> vm.edit { it.copy(days = it.days.move(dayIndex, by)) } },
                onRemove = { vm.edit { it.copy(days = it.days.filterIndexed { j, _ -> j != dayIndex }) } },
                onAddExercise = { targetDay = dayIndex; onPickExercise() },
                onDescribe = { targetDay = dayIndex; onDescribe() },
            )
        }
        item {
            OutlinedButton(
                onClick = { vm.edit { it.copy(days = it.days + RoutineDay(name = "Day ${it.days.size + 1}", exercises = emptyList())) } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Add a day") }
        }
        item {
            OutlinedTextField(
                r.notes, { v -> vm.edit { it.copy(notes = v) } },
                label = { Text("Notes") }, modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
            )
        }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete ${r.name}?") },
        text = { Text("Your logged workouts stay. Only the plan is removed.") },
        confirmButton = { TextButton({ vm.delete(onDone) }) { Text("Delete", color = LvlColors.Red) } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("Keep") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayEditor(
    day: RoutineDay,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    byId: Map<String, Exercise>,
    unit: WeightUnit,
    onEdit: ((RoutineDay) -> RoutineDay) -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onAddExercise: () -> Unit,
    onDescribe: () -> Unit,
) {
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(day.name, { v -> onEdit { it.copy(name = v) } }, singleLine = true, label = { Text("Day") }, modifier = Modifier.weight(1f))
            IconButton({ onMove(-1) }, enabled = canMoveUp) { Icon(Icons.Filled.KeyboardArrowUp, "Move day up") }
            IconButton({ onMove(1) }, enabled = canMoveDown) { Icon(Icons.Filled.KeyboardArrowDown, "Move day down") }
            IconButton(onRemove) { Icon(Icons.Filled.Close, "Remove day") }
        }
        Text(
            if (day.weekdays.isEmpty()) "Not pinned: comes up next in rotation" else "On these days",
            style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted,
        )
        val locale = LocalConfiguration.current.locales[0]
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            DayOfWeek.entries.forEach { d ->
                FilterChip(d in day.weekdays, { onEdit { it.toggleWeekday(d) } }, { Text(d.getDisplayName(TextStyle.SHORT, locale)) })
            }
        }
        day.exercises.forEachIndexed { i, pe ->
            PlannedExerciseEditor(
                pe = pe,
                exercise = byId[pe.exerciseId],
                unit = unit,
                linkedToPrevious = i > 0 && pe.supersetGroup != null && pe.supersetGroup == day.exercises[i - 1].supersetGroup,
                canLink = i > 0,
                onEdit = { f -> onEdit { it.editExercise(i, f) } },
                onMove = { by -> onEdit { it.copy(exercises = it.exercises.move(i, by)) } },
                onRemove = { onEdit { it.copy(exercises = it.exercises.filterIndexed { j, _ -> j != i }) } },
                onToggleSuperset = { onEdit { it.toggleSuperset(i) } },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onAddExercise, Modifier.weight(1f)) { Text("Add exercise") }
            OutlinedButton(onDescribe, Modifier.weight(1f)) { Text("Describe it") }
        }
    }
}

@Composable
private fun PlannedExerciseEditor(
    pe: PlannedExercise,
    exercise: Exercise?,
    unit: WeightUnit,
    linkedToPrevious: Boolean,
    canLink: Boolean,
    onEdit: ((PlannedExercise) -> PlannedExercise) -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onToggleSuperset: () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    var preview by rememberSaveable { mutableStateOf(false) }
    val tracking = exercise?.tracking ?: Tracking.WEIGHT_REPS
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        if (linkedToPrevious) Text("SUPERSET with the one above", style = MaterialTheme.typography.labelSmall, color = LvlColors.Accent)
        val name = exercise?.name ?: "Unknown exercise"
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ExerciseThumb(pe.exerciseId, name, size = 72.dp, onClick = { preview = true })
            Column(Modifier.weight(1f)) {
                Column(Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Hide sets" else "Edit sets") { open = !open }.padding(vertical = 6.dp)) {
                    Text(name, style = MaterialTheme.typography.titleSmall)
                    Text(summary(pe, tracking, unit), style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    IconButton({ onMove(-1) }) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
                    IconButton({ onMove(1) }) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
                    IconButton(onRemove) { Icon(Icons.Filled.Close, "Remove exercise") }
                }
            }
        }
        if (preview && exercise != null) {
            ExercisePreviewDialog(exercise.id, exercise.name, exercise.muscleSummary(), onDismiss = { preview = false })
        }
        if (!open) return@Column
        pe.sets.forEachIndexed { si, set ->
            SetRow(
                index = si, set = set, tracking = tracking, unit = unit,
                onChange = { ns -> onEdit { it.copy(sets = it.sets.mapIndexed { j, s -> if (j == si) ns else s }) } },
                onRemove = { onEdit { it.copy(sets = it.sets.filterIndexed { j, _ -> j != si }) } },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ onEdit { it.addSet() } }) { Text("Add set") }
            if (canLink) TextButton(onToggleSuperset) { Text(if (linkedToPrevious) "Unlink superset" else "Superset with above") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Rest (s)", pe.restSeconds.toString(), Modifier.width(110.dp)) { v -> v.toIntOrNull()?.let { s -> onEdit { it.copy(restSeconds = s.coerceIn(0, 900)) } } }
            OutlinedTextField(pe.notes, { v -> onEdit { it.copy(notes = v) } }, label = { Text("Notes") }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun SetRow(index: Int, set: PlannedSet, tracking: Tracking, unit: WeightUnit, onChange: (PlannedSet) -> Unit, onRemove: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton({ onChange(set.copy(type = set.type.next())) }, Modifier.width(96.dp)) {
            Text(if (set.type == SetType.WORKING) "Set ${index + 1}" else set.type.label, style = MaterialTheme.typography.labelMedium)
        }
        when (tracking) {
            Tracking.WEIGHT_REPS, Tracking.REPS -> {
                NumberField("Reps", set.reps?.toString().orEmpty(), Modifier.weight(1f)) { onChange(set.copy(reps = it.toIntOrNull())) }
                if (tracking == Tracking.WEIGHT_REPS) {
                    NumberField(unit.label, set.weightKg?.let { formatNumber(unit.fromKg(it)) }.orEmpty(), Modifier.weight(1f), decimal = true) {
                        onChange(set.copy(weightKg = it.replace(',', '.').toDoubleOrNull()?.let(unit::toKg)))
                    }
                }
            }
            Tracking.TIME, Tracking.CARDIO -> {
                val minutes = tracking == Tracking.CARDIO
                NumberField(if (minutes) "Minutes" else "Seconds", set.seconds?.let { if (minutes) it / 60 else it }?.toString().orEmpty(), Modifier.weight(1f)) {
                    onChange(set.copy(seconds = it.toIntOrNull()?.let { v -> if (minutes) v * 60 else v }))
                }
            }
            Tracking.DISTANCE -> NumberField("Metres", set.meters?.toString().orEmpty(), Modifier.weight(1f)) { onChange(set.copy(meters = it.toIntOrNull())) }
        }
        IconButton(onRemove) { Icon(Icons.Filled.Close, "Remove set ${index + 1}") }
    }
}

@Composable
internal fun NumberField(label: String, value: String, modifier: Modifier = Modifier, decimal: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier,
    )
}

internal fun summary(pe: PlannedExercise, tracking: Tracking, unit: WeightUnit): String =
    if (pe.sets.isEmpty()) "No sets" else "${setsSummary(pe, tracking, unit)} · rest ${pe.restSeconds}s"

/** "4 × 8 reps @ 60 kg", or "3 × 12/10/8 reps" when the sets differ. */
internal fun setsSummary(pe: PlannedExercise, tracking: Tracking, unit: WeightUnit): String {
    val working = pe.sets.count { it.type != SetType.WARMUP }
    val reps = pe.sets.filter { it.type != SetType.WARMUP }.ifEmpty { pe.sets }.map { it.reps?.toString() ?: "?" }
        .let { if (it.distinct().size == 1) it.first() else it.joinToString("/") }
    val first = pe.sets.firstOrNull { it.type != SetType.WARMUP } ?: pe.sets.firstOrNull() ?: return "No sets"
    val what = when (tracking) {
        Tracking.WEIGHT_REPS -> "$reps reps" + (first.weightKg?.let { " @ ${formatNumber(unit.fromKg(it))} ${unit.label}" } ?: "")
        Tracking.REPS -> "$reps reps"
        Tracking.TIME -> "${first.seconds ?: "?"} s"
        Tracking.CARDIO -> "${(first.seconds ?: 0) / 60} min"
        Tracking.DISTANCE -> "${first.meters ?: "?"} m"
    }
    return "$working × $what"
}
