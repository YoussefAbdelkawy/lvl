package lvl.feature.session

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import lvl.core.data.ActiveSession
import lvl.core.designsystem.EmptyState
import lvl.core.designsystem.ExerciseThumb
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.Panel
import lvl.core.designsystem.formatClock
import lvl.core.designsystem.formatNumber
import lvl.core.model.Equipment
import lvl.core.model.Exercise
import lvl.core.model.SetType
import lvl.core.model.Tracking
import lvl.core.model.WeightUnit
import lvl.core.model.WorkoutSet
import lvl.core.stats.Plates

@Composable
fun SessionScreen(
    pickedExercise: StateFlow<String?>,
    onPickExercise: () -> Unit,
    onPickConsumed: () -> Unit,
    onFinished: (workoutId: String?) -> Unit,
    vm: SessionViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val byId by vm.byId.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val editing by vm.editing.collectAsStateWithLifecycle()
    val picked by pickedExercise.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(Unit) { vm.prEvents.collect { haptics.performHapticFeedback(HapticFeedbackType.LongPress) } }
    // The lock-screen "Set done" button needs this on Android 13+. Asked once, on the first workout; a no keeps everything else working.
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val session = when (val s = state) {
        SessionState.Loading -> return
        SessionState.None -> {
            EmptyState("No workout running", "Start one from Today.")
            return
        }
        is SessionState.Open -> s.session
    }
    val workoutId = session.workout.id
    LaunchedEffect(picked) {
        picked?.let { vm.addExercise(workoutId, it); onPickConsumed() }
    }

    var confirmFinish by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var swapSlot by rememberSaveable { mutableStateOf<Int?>(null) }
    val slots = session.sets.groupBy { it.slot }.toSortedMap().values.toList()

    // Resume exactly where it was: open on the first exercise with a set still to do.
    val firstOpen = slots.indexOfFirst { slot -> slot.any { !it.done } }.coerceAtLeast(0)
    val list = rememberLazyListState(initialFirstVisibleItemIndex = firstOpen)

    Column(Modifier.fillMaxSize()) {
        Header(session, onFinish = { confirmFinish = true }, onDiscard = { confirmDiscard = true })
        RestBar(session.workout.restEndsAt, onChange = { vm.changeRest(workoutId, it) })
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(slots, key = { it.first().slot }) { sets ->
                val ex = byId[sets.first().exerciseId]
                SlotCard(
                    sets = sets,
                    exercise = ex,
                    unit = settings.unit,
                    editing = editing,
                    linked = sets.first().supersetGroup != null,
                    onToggle = { vm.toggle(it) },
                    onEdit = { vm.editing.value = if (editing == it) null else it },
                    onUpdate = vm::update,
                    onCycleType = { vm.cycleType(it.id, it.type) },
                    onAddSet = { vm.addSet(workoutId, sets.first().slot) },
                    onRemoveSet = { vm.removeSet(it) },
                    onWarmups = { vm.addWarmups(workoutId, sets.first().slot) },
                    onSwap = { swapSlot = sets.first().slot },
                )
            }
            item {
                OutlinedButton(onPickExercise, Modifier.fillMaxWidth().padding(bottom = 24.dp)) { Text("Add exercise") }
            }
        }
    }

    swapSlot?.let { slot ->
        val current = session.sets.firstOrNull { it.slot == slot && !it.done }
        val alts = current?.let { vm.alternatives(it.exerciseId) }.orEmpty()
        AlertDialog(
            onDismissRequest = { swapSlot = null },
            title = { Text("Machine busy? Try one of these") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (alts.isEmpty()) Text("No close match in the library.", color = LvlColors.Muted)
                    alts.forEach { alt ->
                        Panel(Modifier.fillMaxWidth(), onClick = { vm.swap(workoutId, slot, alt); swapSlot = null }) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ExerciseThumb(alt.id, alt.name, size = 56.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(alt.name, style = MaterialTheme.typography.titleSmall)
                                    Text(alt.equipment.label + " · " + alt.primary.joinToString { it.label }, color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    Text("Remaining sets move over, with the weight converted or taken from your last time.", style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)
                }
            },
            confirmButton = { TextButton({ swapSlot = null }) { Text("Cancel") } },
        )
    }

    if (confirmFinish) {
        val open = session.sets.count { !it.done }
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text("Finish workout?") },
            text = { Text(if (open == 0) "Nice work." else "$open set${if (open == 1) "" else "s"} not done will be left out.") },
            confirmButton = { TextButton({ confirmFinish = false; vm.finish(workoutId, onFinished) }) { Text("Finish") } },
            dismissButton = { TextButton({ confirmFinish = false }) { Text("Keep going") } },
        )
    }
    if (confirmDiscard) AlertDialog(
        onDismissRequest = { confirmDiscard = false },
        title = { Text("Discard this workout?") },
        text = { Text("Nothing from it will be saved.") },
        confirmButton = { TextButton({ confirmDiscard = false; vm.discard(workoutId) { onFinished(null) } }) { Text("Discard", color = LvlColors.Red) } },
        dismissButton = { TextButton({ confirmDiscard = false }) { Text("Keep") } },
    )
}

@Composable
private fun Header(session: ActiveSession, onFinish: () -> Unit, onDiscard: () -> Unit) {
    val elapsed by produceState(0L, session.workout.startedAt) {
        while (true) {
            value = (System.currentTimeMillis() - session.workout.startedAt) / 1000
            delay(1_000)
        }
    }
    var menu by remember { mutableStateOf(false) }
    val done = session.sets.count { it.done }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(session.workout.name, style = MaterialTheme.typography.headlineSmall)
            Text("${formatClock(elapsed)} · $done of ${session.sets.size} sets", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
        }
        Button(onFinish) { Text("Finish") }
        Box {
            IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "Workout options") }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text("Discard workout") }, { menu = false; onDiscard() })
            }
        }
    }
}

@Composable
private fun RestBar(endsAt: Long?, onChange: (Long?) -> Unit) {
    if (endsAt == null) return
    val haptics = LocalHapticFeedback.current
    val left by produceState(endsAt - System.currentTimeMillis(), endsAt) {
        while (true) {
            value = endsAt - System.currentTimeMillis()
            if (value <= 0) break
            delay(250)
        }
    }
    LaunchedEffect(left <= 0) {
        if (left <= 0) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onChange(null)
        }
    }
    Column(Modifier.fillMaxWidth().background(LvlColors.Panel).padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Rest  ${formatClock((left + 999) / 1000)}", style = MaterialTheme.typography.titleMedium, color = LvlColors.Accent, modifier = Modifier.weight(1f))
            TextButton({ onChange(endsAt + 30_000) }) { Text("+30 s") }
            TextButton({ onChange(null) }) { Text("Skip") }
        }
    }
}

@Composable
private fun SlotCard(
    sets: List<WorkoutSet>,
    exercise: Exercise?,
    unit: WeightUnit,
    editing: String?,
    linked: Boolean,
    onToggle: (WorkoutSet) -> Unit,
    onEdit: (String) -> Unit,
    onUpdate: (setId: String, reps: Int?, weightKg: Double?, seconds: Int?, meters: Int?) -> Unit,
    onCycleType: (WorkoutSet) -> Unit,
    onAddSet: () -> Unit,
    onRemoveSet: (String) -> Unit,
    onWarmups: () -> Unit,
    onSwap: () -> Unit,
) {
    val tracking = exercise?.tracking ?: Tracking.WEIGHT_REPS
    var menu by remember { mutableStateOf(false) }
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (linked) Text("SUPERSET", style = MaterialTheme.typography.labelSmall, color = LvlColors.Accent)
                Text(exercise?.name ?: "Exercise", style = MaterialTheme.typography.titleMedium)
                sets.first().note.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted) }
            }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "Options for ${exercise?.name ?: "exercise"}") }
                DropdownMenu(menu, { menu = false }) {
                    if (sets.any { !it.done }) DropdownMenuItem({ Text("Machine busy? Swap") }, { menu = false; onSwap() })
                    if (tracking == Tracking.WEIGHT_REPS) DropdownMenuItem({ Text("Add warm-up sets") }, { menu = false; onWarmups() })
                    DropdownMenuItem({ Text("Add a set") }, { menu = false; onAddSet() })
                }
            }
        }
        var working = 0
        sets.forEach { s ->
            val label = if (s.type == SetType.WARMUP) "W" else (++working).toString() + s.type.short
            SetRow(s, label, tracking, unit, exercise?.equipment, open = editing == s.id, name = exercise?.name.orEmpty(),
                onToggle = { onToggle(s) }, onEdit = { onEdit(s.id) }, onUpdate = onUpdate,
                onCycleType = { onCycleType(s) }, onRemove = { onRemoveSet(s.id) })
        }
    }
}

@Composable
private fun SetRow(
    s: WorkoutSet,
    label: String,
    tracking: Tracking,
    unit: WeightUnit,
    equipment: Equipment?,
    open: Boolean,
    name: String,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onUpdate: (setId: String, reps: Int?, weightKg: Double?, seconds: Int?, meters: Int?) -> Unit,
    onCycleType: () -> Unit,
    onRemove: () -> Unit,
) {
    val rowColor = if (s.done) LvlColors.Green.copy(alpha = 0.08f) else LvlColors.Panel
    Column(Modifier.fillMaxWidth().background(rowColor, RoundedCornerShape(8.dp))) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clickable(role = Role.Button, onClickLabel = "Change set type") { onCycleType() },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.titleMedium, color = if (s.type == SetType.WARMUP) LvlColors.Muted else LvlColors.Text)
            }
            Row(Modifier.weight(1f).clickable(onClickLabel = "Change values") { onEdit() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Value(valueText(s, tracking, unit), open)
                if (s.isPr) PrChip()
            }
            Checkbox(
                checked = s.done,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(checkedColor = LvlColors.Green, checkmarkColor = LvlColors.Background, uncheckedColor = LvlColors.Accent),
                modifier = Modifier.size(48.dp).semantics { contentDescription = "Log set $label of $name" },
            )
        }
        if (open) Steppers(s, tracking, unit, equipment, onUpdate, onRemove)
    }
}

@Composable
private fun Value(text: String, open: Boolean) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier
            .border(1.dp, if (open) LvlColors.Accent else LvlColors.Line, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 2.dp),
    )
}

@Composable
private fun PrChip() {
    Text(
        "PR",
        style = MaterialTheme.typography.labelMedium,
        color = LvlColors.Background,
        modifier = Modifier.padding(start = 8.dp).background(LvlColors.Gold, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

internal fun valueText(s: WorkoutSet, tracking: Tracking, unit: WeightUnit): String = when (tracking) {
    Tracking.WEIGHT_REPS -> "${s.weightKg?.let { formatNumber(unit.fromKg(it)) } ?: "–"} ${unit.label} × ${s.reps ?: "–"}"
    Tracking.REPS -> "${s.reps ?: "–"} reps" + (s.weightKg?.takeIf { it > 0 }?.let { " +${formatNumber(unit.fromKg(it))} ${unit.label}" } ?: "")
    Tracking.TIME -> "${s.seconds ?: 0} s"
    Tracking.CARDIO -> "${(s.seconds ?: 0) / 60} min" + (s.meters?.let { " · ${formatNumber(it / 1000.0)} km" } ?: "")
    Tracking.DISTANCE -> "${s.meters ?: 0} m" + (s.weightKg?.let { " @ ${formatNumber(unit.fromKg(it))} ${unit.label}" } ?: "")
}

/** Weight step in the user's unit for a piece of equipment. */
internal fun weightStep(unit: WeightUnit, equipment: Equipment?): Double = when {
    unit == WeightUnit.LB -> 5.0
    equipment == Equipment.DUMBBELL || equipment == Equipment.KETTLEBELL -> 2.0
    else -> 2.5
}

@Composable
private fun Steppers(
    s: WorkoutSet,
    tracking: Tracking,
    unit: WeightUnit,
    equipment: Equipment?,
    onUpdate: (setId: String, reps: Int?, weightKg: Double?, seconds: Int?, meters: Int?) -> Unit,
    onRemove: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (tracking == Tracking.WEIGHT_REPS || tracking == Tracking.DISTANCE || (tracking == Tracking.REPS && (s.weightKg ?: 0.0) > 0)) {
            val step = weightStep(unit, equipment)
            val shown = s.weightKg?.let(unit::fromKg) ?: 0.0
            Stepper("Weight (${unit.label})", formatNumber(shown)) { dir ->
                onUpdate(s.id, null, unit.toKg((shown + dir * step).coerceAtLeast(0.0)), null, null)
            }
            if (equipment == Equipment.BARBELL && shown > 0) {
                val l = Plates.perSide(shown, unit)
                Text(
                    if (l.perSide.isEmpty()) "Empty bar (${formatNumber(Plates.BAR.getValue(unit))} ${unit.label})"
                    else "Each side: " + l.perSide.joinToString(" + ") { formatNumber(it) } + (if (l.remainder > 0) " (+${formatNumber(l.remainder)} not loadable)" else ""),
                    style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted,
                )
            }
        }
        when (tracking) {
            Tracking.WEIGHT_REPS, Tracking.REPS -> Stepper("Reps", (s.reps ?: 0).toString()) { dir ->
                onUpdate(s.id, ((s.reps ?: 0) + dir).coerceAtLeast(0), null, null, null)
            }
            Tracking.TIME -> Stepper("Seconds", (s.seconds ?: 0).toString()) { dir -> onUpdate(s.id, null, null, ((s.seconds ?: 0) + dir * 5).coerceAtLeast(0), null) }
            Tracking.CARDIO -> {
                Stepper("Minutes", ((s.seconds ?: 0) / 60).toString()) { dir -> onUpdate(s.id, null, null, ((s.seconds ?: 0) + dir * 60).coerceAtLeast(0), null) }
                Stepper("Distance (km)", formatNumber((s.meters ?: 0) / 1000.0)) { dir -> onUpdate(s.id, null, null, null, ((s.meters ?: 0) + dir * 100).coerceAtLeast(0)) }
            }
            Tracking.DISTANCE -> Stepper("Metres", (s.meters ?: 0).toString()) { dir -> onUpdate(s.id, null, null, null, ((s.meters ?: 0) + dir * 5).coerceAtLeast(0)) }
        }
        TextButton(onRemove) { Text("Remove this set", color = LvlColors.Red) }
    }
}

@Composable
private fun Stepper(label: String, value: String, onStep: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = LvlColors.Muted)
        IconButton({ onStep(-1) }, Modifier.semantics { contentDescription = "Less $label" }) { Text("−", style = MaterialTheme.typography.headlineSmall) }
        Text(value, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 64.dp))
        IconButton({ onStep(1) }) { Icon(Icons.Filled.Add, "More $label") }
    }
}
