package lvl.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import lvl.core.data.HunterRepository
import lvl.core.data.NextDay
import lvl.core.data.QuestBoard
import lvl.core.data.QuestRepository
import lvl.core.data.RoutineRepository
import lvl.core.data.SessionRepository
import lvl.core.data.Settings
import lvl.core.data.SettingsRepository
import lvl.core.designsystem.GlowPanel
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.Panel
import lvl.core.designsystem.SectionLabel
import lvl.core.designsystem.formatNumber
import lvl.core.model.Exercise
import lvl.core.model.Routine
import lvl.core.model.RoutineDay
import lvl.core.stats.HunterState
import lvl.feature.hunter.HunterSummary
import lvl.feature.hunter.RecoveryPanel
import lvl.core.stats.Plates
import lvl.core.stats.QuestKind
import lvl.core.stats.QuestProgress
import lvl.core.stats.Streak

data class TodayState(
    val loading: Boolean = true,
    val active: ActiveSession? = null,
    val next: NextDay? = null,
    val exercises: Map<String, Exercise> = emptyMap(),
    val board: QuestBoard? = null,
    val settings: Settings = Settings(),
    val hunter: HunterState? = null,
    val routines: List<Routine> = emptyList(),
)

@HiltViewModel
class TodayViewModel @Inject constructor(
    private val sessions: SessionRepository,
    private val quests: QuestRepository,
    private val routines: RoutineRepository,
    exercises: ExerciseRepository,
    settings: SettingsRepository,
    hunter: HunterRepository,
) : ViewModel() {
    private val base = combine(sessions.observeActive(), routines.observeAll(), sessions.observeHistory(), exercises.observeAll()) { active, all, _, ex ->
        TodayState(false, active, if (active == null) sessions.nextDay() else null, ex.associateBy { it.id }, routines = all)
    }

    val state = combine(base, quests.observeBoard(), settings.settings, hunter.observeState()) { s, board, set, h ->
        s.copy(board = board, settings = set, hunter = h)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState())

    /** A blank routine, opened straight in the editor. */
    fun newRoutine(onCreated: (Long) -> Unit) = viewModelScope.launch {
        onCreated(routines.save(Routine(name = "New routine", days = listOf(RoutineDay(name = "Day 1", exercises = emptyList())))))
    }

    fun start(next: NextDay?, onStarted: () -> Unit) = viewModelScope.launch { sessions.start(next); onStarted() }

    /** The comeback card's lighter start: 90% of last time's working weights. */
    fun startLighter(next: NextDay?, onStarted: () -> Unit) = viewModelScope.launch {
        val unit = state.value.settings.unit
        sessions.start(next, loadFactor = 0.9, stepKg = unit.toKg(Plates.step(unit)))
        onStarted()
    }

    fun didItAsPlanned(next: NextDay, onLogged: (String) -> Unit) = viewModelScope.launch { onLogged(sessions.logAsPlanned(next)) }

    fun pick(id: String) = viewModelScope.launch { quests.pick(id) }
    fun reroll() = viewModelScope.launch { quests.reroll() }
    fun skipWeek() = viewModelScope.launch { quests.skipWeek() }
    fun claim(id: String) = viewModelScope.launch { quests.claim(id) }
}

@Composable
fun TodayScreen(
    onOpenSession: () -> Unit,
    onOpenResults: (String) -> Unit,
    onOpenTrain: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenRoutine: (Long) -> Unit = {},
    vm: TodayViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    if (s.loading) return
    var picking by rememberSaveable { mutableStateOf(false) }
    // The game layer (Essence, quests, comeback) shows only with a board and Focus mode off.
    val board = s.board?.takeIf { !s.settings.focusMode }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Today", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            if (board != null) {
                Text(
                    "Essence ${board.essence}",
                    style = MaterialTheme.typography.titleMedium, color = LvlColors.Accent,
                    modifier = Modifier.semantics { contentDescription = "Essence: ${board.essence}" },
                )
            }
            IconButton(onOpenSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = LvlColors.Muted) }
        }
        // Home opens on the hunter: who you are today, then what to do about it.
        val hunter = s.hunter
        if (hunter != null && !s.settings.focusMode) {
            HunterSummary(hunter)
            RecoveryPanel(hunter.recovery)
        }
        val active = s.active
        val next = s.next
        if (board != null && active == null && board.comeback) ComebackCard(board.daysAway ?: 0) { vm.startLighter(next, onOpenSession) }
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
                OutlinedButton({ picking = true }, Modifier.fillMaxWidth()) { Text("Choose another workout") }
                if (next.day.exercises.isNotEmpty()) {
                    TextButton({ vm.didItAsPlanned(next, onOpenResults) }, Modifier.fillMaxWidth()) { Text("Already did it as planned") }
                }
            }
            else -> GlowPanel(Modifier.fillMaxWidth()) {
                Text("No routine yet", style = MaterialTheme.typography.headlineSmall)
                Text("Pick a classic split in Train, or just start and add exercises as you go.", color = LvlColors.Muted)
                Button({ vm.start(null, onOpenSession) }, Modifier.fillMaxWidth()) { Text("Start empty workout") }
                OutlinedButton(onOpenTrain, Modifier.fillMaxWidth()) { Text("Choose a routine") }
                TextButton({ vm.newRoutine(onOpenRoutine) }, Modifier.fillMaxWidth()) { Text("Create my own routine") }
            }
        }
        if (board != null) Quests(board, s, vm)
    }
    if (picking) {
        WorkoutPicker(
            routines = s.routines,
            onPick = { routine, day -> picking = false; vm.start(NextDay(routine, day), onOpenSession) },
            onEmpty = { picking = false; vm.start(null, onOpenSession) },
            onCreate = { picking = false; vm.newRoutine(onOpenRoutine) },
            onDismiss = { picking = false },
        )
    }
}

/** Every saved routine day, plus an empty workout or a new routine. */
@Composable
private fun WorkoutPicker(
    routines: List<Routine>,
    onPick: (Routine, Int) -> Unit,
    onEmpty: () -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start a workout") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                routines.sortedByDescending { it.active }.forEach { r ->
                    Text(
                        r.name.uppercase() + if (r.active) " · ACTIVE" else "",
                        style = MaterialTheme.typography.labelMedium, color = LvlColors.Accent,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    r.days.forEachIndexed { i, d ->
                        TextButton({ onPick(r, i) }, Modifier.fillMaxWidth()) {
                            Text(d.name, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                if (routines.isEmpty()) Text("No saved routines yet.", color = LvlColors.Muted)
                OutlinedButton(onEmpty, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Empty workout") }
                OutlinedButton(onCreate, Modifier.fillMaxWidth()) { Text("Create a routine") }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        containerColor = LvlColors.Panel,
    )
}

@Composable
private fun ComebackCard(daysAway: Long, onStartLighter: () -> Unit) {
    Panel(Modifier.fillMaxWidth()) {
        Text("RETURN OF THE HUNTER", style = MaterialTheme.typography.labelMedium, color = LvlColors.Gold)
        Text("Welcome back", style = MaterialTheme.typography.titleLarge)
        Text(
            "$daysAway days away, and nothing was lost: stats never go down. Your next 2 sessions earn 25% more XP. " +
                "Ease in at 90% of last time's weights if you like.",
            color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall,
        )
        OutlinedButton(onStartLighter, Modifier.fillMaxWidth()) { Text("Start lighter session") }
    }
}

@Composable
private fun StreakRow(streak: Streak) {
    val tokens = if (streak.tokensLeft == 1) "1 Rest Token" else "${streak.tokensLeft} Rest Tokens"
    Panel(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (streak.weeks == 1) "1 week streak" else "${streak.weeks} week streak",
                style = MaterialTheme.typography.titleMedium, color = LvlColors.Accent, modifier = Modifier.weight(1f),
            )
            Text("Best ${streak.best}", style = MaterialTheme.typography.labelMedium, color = LvlColors.Muted)
        }
        Text(
            (if (streak.thisWeekDone) "This week's goal is done. " else "This week: ${streak.thisWeek} of ${streak.target} training days. ") +
                "$tokens left this month cover a missed week.",
            style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted,
        )
    }
}

@Composable
private fun Quests(board: QuestBoard, s: TodayState, vm: TodayViewModel) {
    StreakRow(board.streak)

    SectionLabel("Daily quest")
    QuestCard(board.daily, s, claimed = board.dailyClaimed, onClaim = { vm.claim(board.daily.quest.id) })

    SectionLabel("Weekly quests")
    when {
        board.skipped -> Text("Weekly quests are off this week. They come back on Monday.", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
        else -> {
            board.picked.forEach { p -> QuestCard(p, s, claimed = p.quest.id in board.claimed, onClaim = { vm.claim(p.quest.id) }) }
            if (board.offers.isNotEmpty()) {
                Text(
                    "Pick ${2 - board.picked.size} of these for this week. They're invitations, not orders.",
                    color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall,
                )
                board.offers.forEach { p -> QuestCard(p, s, onPick = { vm.pick(p.quest.id) }) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (board.canReroll) TextButton(vm::reroll, Modifier.weight(1f)) { Text("Reroll") }
                    if (board.picked.isEmpty()) TextButton(vm::skipWeek, Modifier.weight(1f)) { Text("Not this week") }
                }
            }
        }
    }
}

@Composable
private fun QuestCard(
    p: QuestProgress,
    s: TodayState,
    claimed: Boolean = false,
    onClaim: (() -> Unit)? = null,
    onPick: (() -> Unit)? = null,
) {
    val q = p.quest
    val unit = s.settings.unit
    val detail = if (q.kind == QuestKind.BEAT_TOP_SET && q.weightKg != null) {
        "${q.detail} (${formatNumber(Math.round(unit.fromKg(q.weightKg!!) * 10) / 10.0)} ${unit.label})"
    } else q.detail
    val status = when {
        claimed -> "Claimed +${q.essence} Essence"
        p.done -> "Complete"
        else -> "${progressText(p)} · +${q.essence} Essence"
    }
    Panel(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(q.title, style = MaterialTheme.typography.titleMedium, color = if (p.done) LvlColors.Green else LvlColors.Text)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)
        if (onPick == null) {
            LinearProgressIndicator(
                progress = { p.fraction.toFloat() },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = if (p.done) LvlColors.Green else LvlColors.Accent,
                trackColor = LvlColors.Line,
                drawStopIndicator = {},
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(status, style = MaterialTheme.typography.labelMedium, color = if (claimed) LvlColors.Muted else LvlColors.Accent, modifier = Modifier.weight(1f))
            when {
                onPick != null -> OutlinedButton(onPick) { Text("Pick") }
                p.done && !claimed && onClaim != null -> Button(
                    onClaim,
                    colors = ButtonDefaults.buttonColors(containerColor = LvlColors.Gold, contentColor = LvlColors.Background),
                ) { Text("Claim") }
            }
        }
    }
}

private fun progressText(p: QuestProgress): String {
    val q = p.quest
    val n = "%,d".format(p.current)
    val t = "%,d".format(q.target)
    return when (q.kind) {
        QuestKind.BEAT_TOP_SET -> if (p.current == 0) "Not yet" else "Best today: $n of $t reps"
        QuestKind.SHOW_UP -> "Not yet"
        QuestKind.STEPS -> "$n / $t steps"
        QuestKind.MOBILITY, QuestKind.CARDIO_MINUTES -> "$n / $t min"
        QuestKind.TRAIN_GROUP, QuestKind.TRAINING_DAYS, QuestKind.STEP_DAYS, QuestKind.SENSE_DAYS -> "$n / $t days"
        QuestKind.ALL_GROUPS -> "$n / $t groups"
    }
}
