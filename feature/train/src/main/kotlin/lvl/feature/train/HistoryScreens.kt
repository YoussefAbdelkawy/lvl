package lvl.feature.train

import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import lvl.core.data.ExerciseRecords
import lvl.core.data.ExerciseRepository
import lvl.core.data.HistoryRepository
import lvl.core.data.LoggedWorkout
import lvl.core.data.SessionRepository
import lvl.core.data.Settings
import lvl.core.data.SettingsRepository
import lvl.core.designsystem.EmptyState
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.Panel
import lvl.core.designsystem.SectionLabel
import lvl.core.designsystem.formatClock
import lvl.core.designsystem.formatNumber
import lvl.core.model.SetType
import lvl.core.model.WeightUnit
import lvl.core.model.WorkoutSet
import lvl.core.model.WorkoutSource

/** The day a workout happened on, in the zone it happened in: travelling never moves it to another day. */
internal fun LoggedWorkout.date(): LocalDate = Instant.ofEpochMilli(workout.startedAt).atZone(ZoneId.of(workout.zone)).toLocalDate()

@HiltViewModel
class HistoryViewModel @Inject constructor(
    history: HistoryRepository,
    exercises: ExerciseRepository,
    settings: SettingsRepository,
    private val sessions: SessionRepository,
) : ViewModel() {
    val workouts = history.observeWorkouts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val names = exercises.observeAll().map { l -> l.associate { it.id to it.name } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val settings = settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    val records = workouts.map { it?.let(HistoryRepository::records) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun delete(id: String, onDone: () -> Unit) = viewModelScope.launch { sessions.delete(id); onDone() }
}

@Composable
fun HistoryScreen(onOpenWorkout: (String) -> Unit, vm: HistoryViewModel = hiltViewModel()) {
    val workouts by vm.workouts.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val all = workouts ?: return
    if (all.isEmpty()) {
        EmptyState("No workouts yet", "Finished workouts show up here, by day.")
        return
    }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(all.first().date()).toString()) }
    val ym = YearMonth.parse(month)
    val inMonth = all.filter { YearMonth.from(it.date()) == ym }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            MonthCalendar(ym, all.map { it.date() }.toSet(), onMonth = { month = it.toString() })
        }
        item { SectionLabel("${inMonth.size} workout${if (inMonth.size == 1) "" else "s"}") }
        items(inMonth, key = { it.workout.id }) { w -> WorkoutCard(w, settings.unit) { onOpenWorkout(w.workout.id) } }
        item { Box(Modifier.padding(bottom = 24.dp)) }
    }
}

@Composable
private fun MonthCalendar(month: YearMonth, trained: Set<LocalDate>, onMonth: (YearMonth) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val firstDay = WeekFields.of(locale).firstDayOfWeek
    val lead = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
    val cells = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    val count = trained.count { YearMonth.from(it) == month }
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ onMonth(month.minusMonths(1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month") }
            Text(
                month.month.getDisplayName(TextStyle.FULL, locale) + " " + month.year,
                style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
            )
            IconButton({ onMonth(month.plusMonths(1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month") }
        }
        Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "$count training days this month" }) {
            Row {
                (0..6).forEach { i ->
                    Text(
                        firstDay.plus(i.toLong()).getDisplayName(TextStyle.NARROW, locale),
                        Modifier.weight(1f), textAlign = TextAlign.Center, color = LvlColors.Muted, style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            cells.chunked(7).forEach { week ->
                Row {
                    (0..6).forEach { i ->
                        val day = week.getOrNull(i)
                        Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                            if (day != null) {
                                val on = day in trained
                                Box(
                                    // Grows with the font size instead of clipping the day number.
                                    Modifier.defaultMinSize(32.dp, 32.dp).background(if (on) LvlColors.Accent.copy(alpha = 0.25f) else LvlColors.Panel, CircleShape)
                                        .semantics(mergeDescendants = true) { contentDescription = if (on) "${day.dayOfMonth}, trained" else "${day.dayOfMonth}" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.bodySmall, color = if (on) LvlColors.Accent else LvlColors.Muted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkoutCard(w: LoggedWorkout, unit: WeightUnit, onClick: () -> Unit) {
    val date = w.date().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    Panel(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(w.workout.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            val prs = w.sets.count { it.isPr }
            if (prs > 0) Text("$prs PR", style = MaterialTheme.typography.labelMedium, color = LvlColors.Gold)
        }
        val extra = when (w.workout.source) {
            WorkoutSource.PLANNED -> " · as planned"
            WorkoutSource.IMPORT -> " · imported"
            WorkoutSource.LIVE -> ""
        }
        Text(
            "$date · ${w.workingSets.size} sets · ${formatNumber(Math.round(unit.fromKg(w.volumeKg)).toDouble())} ${unit.label}$extra",
            style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted,
        )
    }
}

@HiltViewModel
class WorkoutDetailViewModel @Inject constructor(handle: SavedStateHandle, history: HistoryRepository) : ViewModel() {
    private val id: String = checkNotNull(handle["id"])
    val workout = history.observeWorkouts().map { all -> all.firstOrNull { it.workout.id == id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun WorkoutDetailScreen(
    onDone: () -> Unit,
    vm: WorkoutDetailViewModel = hiltViewModel(),
    history: HistoryViewModel = hiltViewModel(),
) {
    val w by vm.workout.collectAsStateWithLifecycle()
    val names by history.names.collectAsStateWithLifecycle()
    val settings by history.settings.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    val workout = w ?: return
    val unit = settings.unit
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.padding(top = 16.dp)) {
                Text(workout.workout.name, style = MaterialTheme.typography.headlineSmall)
                val dur = ((workout.workout.endedAt ?: workout.workout.startedAt) - workout.workout.startedAt) / 1000
                Text(
                    workout.date().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)) + if (dur > 0) " · ${formatClock(dur)}" else "",
                    color = LvlColors.Muted,
                )
            }
        }
        items(workout.sets.groupBy { it.slot }.values.toList(), key = { it.first().id }) { sets ->
            Panel(Modifier.fillMaxWidth()) {
                Text(names[sets.first().exerciseId] ?: "Exercise", style = MaterialTheme.typography.titleSmall)
                sets.forEach { s -> Text(setLine(s, unit), color = if (s.isPr) LvlColors.Gold else LvlColors.Text) }
            }
        }
        item {
            TextButton({ confirm = true }, Modifier.padding(bottom = 24.dp)) { Text("Delete this workout", color = LvlColors.Red) }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Delete this workout?") },
        text = { Text("It disappears from history and charts. Stats already earned stay.") },
        confirmButton = { TextButton({ confirm = false; history.delete(workout.workout.id, onDone) }) { Text("Delete", color = LvlColors.Red) } },
        dismissButton = { TextButton({ confirm = false }) { Text("Keep") } },
    )
}

internal fun setLine(s: WorkoutSet, unit: WeightUnit): String {
    val kind = if (s.type == SetType.WORKING) "" else "${s.type.label} · "
    val what = listOfNotNull(
        s.weightKg?.takeIf { it > 0 }?.let { "${formatNumber(unit.fromKg(it))} ${unit.label}" },
        s.reps?.let { "$it reps" },
        s.seconds?.takeIf { it > 0 }?.let { formatClock(it.toLong()) },
        s.meters?.takeIf { it > 0 }?.let { "$it m" },
    ).joinToString(" × ")
    return kind + what + if (s.isPr) "  · PR" else ""
}

@Composable
fun RecordsScreen(onOpenExercise: (String) -> Unit, vm: HistoryViewModel = hiltViewModel()) {
    val records by vm.records.collectAsStateWithLifecycle()
    val names by vm.names.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val list = records ?: return
    if (list.isEmpty()) {
        EmptyState("No records yet", "Your best lifts show up here once you log a few workouts.")
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Box(Modifier.padding(top = 8.dp)) }
        items(list, key = { it.exerciseId }) { r -> RecordCard(r, names[r.exerciseId] ?: r.exerciseId, settings.unit) { onOpenExercise(r.exerciseId) } }
        item { Box(Modifier.padding(bottom = 24.dp)) }
    }
}

@Composable
private fun RecordCard(r: ExerciseRecords, name: String, unit: WeightUnit, onClick: () -> Unit) {
    Panel(Modifier.fillMaxWidth().clickable(onClickLabel = "Open $name") { onClick() }) {
        Text(name, style = MaterialTheme.typography.titleSmall)
        Text("Est. 1RM ${formatNumber(Math.round(unit.fromKg(r.bestE1rm) * 10) / 10.0)} ${unit.label}", color = LvlColors.Gold, style = MaterialTheme.typography.titleMedium)
        Text(
            "Heaviest ${setLine(r.heaviest.copy(isPr = false), unit)} · Most reps ${setLine(r.mostReps.copy(isPr = false), unit)}",
            style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted,
        )
    }
}
