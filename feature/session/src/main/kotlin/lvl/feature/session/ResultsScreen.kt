package lvl.feature.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import lvl.core.data.ActiveSession
import lvl.core.data.ExerciseRepository
import lvl.core.data.HunterRepository
import lvl.core.data.QuestBoard
import lvl.core.data.QuestRepository
import lvl.core.data.SessionRepository
import lvl.core.data.SettingsRepository
import lvl.core.designsystem.GlowPanel
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.Panel
import lvl.core.designsystem.SectionLabel
import lvl.core.designsystem.formatClock
import lvl.core.designsystem.formatNumber
import lvl.core.model.BodyGroup
import lvl.core.model.Exercise
import lvl.core.model.SetType
import lvl.core.model.WeightUnit
import lvl.core.model.WorkoutSource
import lvl.core.stats.HunterState
import lvl.core.stats.Quest
import lvl.core.stats.Stat

/** One stat's change from a workout. */
data class StatGain(val stat: Stat, val xp: Double, val fromLevel: Int, val toLevel: Int, val progress: Double)

data class ResultsData(
    val session: ActiveSession,
    val exercises: Map<String, Exercise>,
    val unit: WeightUnit,
    val gains: List<StatGain> = emptyList(),
    val groupsUp: List<Pair<BodyGroup, Int>> = emptyList(),
    val levelFrom: Int = 0,
    val levelTo: Int = 0,
    val build: String = "",
    /** The first workout ever: the Awakening (spec section 13). */
    val awakening: Boolean = false,
    val claimed: List<Quest> = emptyList(),
    val board: QuestBoard? = null,
    val focusMode: Boolean = false,
) {
    val essenceEarned get() = (if (session.workout.source == WorkoutSource.IMPORT) 0 else QuestRepository.WORKOUT_ESSENCE) + claimed.sumOf { it.essence }
}

@HiltViewModel
class ResultsViewModel @Inject constructor(
    handle: SavedStateHandle,
    sessions: SessionRepository,
    exercises: ExerciseRepository,
    settings: SettingsRepository,
    hunter: HunterRepository,
    quests: QuestRepository,
) : ViewModel() {
    val data = MutableStateFlow<ResultsData?>(null)

    init {
        val id: String = checkNotNull(handle["id"])
        viewModelScope.launch {
            val s = sessions.workout(id) ?: return@launch
            val set = settings.current()
            val base = ResultsData(s, exercises.all().associateBy { it.id }, set.unit, focusMode = set.focusMode)
            data.value = base
            val g = hunter.gains(id)
            // Rewards are collected here, once: reopening the screen finds nothing left to claim.
            val claimed = quests.claimAll()
            data.value = withGains(base, g.before, g.after).copy(claimed = claimed, board = quests.observeBoard().first())
        }
    }

    companion object {
        fun withGains(base: ResultsData, before: HunterState?, after: HunterState?): ResultsData {
            if (before == null || after == null) return base
            val gains = Stat.entries.mapNotNull { st ->
                val b = before.stats.getValue(st)
                val a = after.stats.getValue(st)
                val xp = a.xp - b.xp
                if (xp < 0.5) null else StatGain(st, xp, b.level, a.level, a.progress)
            }
            val groups = BodyGroup.entries.mapNotNull { g ->
                val a = after.groups.getValue(g).level
                if (a > before.groups.getValue(g).level) g to a else null
            }
            return base.copy(
                gains = gains, groupsUp = groups, levelFrom = before.level, levelTo = after.level,
                build = after.build, awakening = before.level == 0 && after.level > 0,
            )
        }
    }
}

/** After a workout: the summary, then what it gave the hunter (stats, levels, quests, Essence). */
@Composable
fun ResultsScreen(onDone: () -> Unit, vm: ResultsViewModel = hiltViewModel()) {
    val d by vm.data.collectAsStateWithLifecycle()
    val data = d ?: return
    val w = data.session.workout
    val done = data.session.sets.filter { it.done }
    val volumeKg = done.filter { it.type != SetType.WARMUP }.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }
    val prs = done.filter { it.isPr }
    val game = !data.focusMode
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (game && data.awakening) {
            Text("[ SYSTEM ] AWAKENING", style = MaterialTheme.typography.labelLarge, color = LvlColors.Accent)
            Text("You have awakened", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Your first workout is logged. From now on every real set raises your stats, and how you train decides your build.",
                color = LvlColors.Muted, style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Text("Workout complete", style = MaterialTheme.typography.headlineMedium, color = LvlColors.Accent)
        }
        Text(w.name, style = MaterialTheme.typography.titleMedium)
        GlowPanel(Modifier.fillMaxWidth(), color = if (prs.isEmpty()) LvlColors.Accent else LvlColors.Gold) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Summary("Time", formatClock(((w.endedAt ?: w.startedAt) - w.startedAt) / 1000))
                Summary("Sets", done.count { it.type != SetType.WARMUP }.toString())
                Summary("Volume", "${formatNumber(Math.round(data.unit.fromKg(volumeKg)).toDouble())} ${data.unit.label}")
                Summary("PRs", prs.size.toString())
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
        if (game) Rewards(data)
        Button(onDone, Modifier.fillMaxWidth()) { Text("Done") }
    }
}

@Composable
private fun Rewards(data: ResultsData) {
    if (data.levelTo > data.levelFrom || data.awakening) {
        Panel(Modifier.fillMaxWidth()) {
            Text(
                if (data.awakening) "Hunter level ${data.levelTo}" else "Level up! ${data.levelFrom} → ${data.levelTo}",
                style = MaterialTheme.typography.titleLarge, color = LvlColors.Gold,
            )
            Text("Build: ${data.build}", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (data.gains.isNotEmpty()) {
        SectionLabel("Stats gained")
        Panel(Modifier.fillMaxWidth()) {
            data.gains.forEach { g -> GainRow(g) }
            if (data.session.workout.source == WorkoutSource.PLANNED) {
                Text("Logged as planned: 90% of the XP, no PRs.", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (data.groupsUp.isNotEmpty()) {
        Text(
            data.groupsUp.joinToString(" · ") { (g, l) -> "${g.label} reached level $l" },
            color = LvlColors.Accent, style = MaterialTheme.typography.bodyMedium,
        )
    }
    val board = data.board
    if (data.claimed.isNotEmpty() || board?.picked?.isNotEmpty() == true) {
        SectionLabel("Quests")
        Panel(Modifier.fillMaxWidth()) {
            data.claimed.forEach { q ->
                Row(Modifier.fillMaxWidth()) {
                    Text("✓ ${q.title}", color = LvlColors.Green, modifier = Modifier.weight(1f))
                    Text("+${q.essence}", color = LvlColors.Accent)
                }
            }
            board?.picked?.filter { p -> data.claimed.none { it.id == p.quest.id } && !p.done }?.forEach { p ->
                Row(Modifier.fillMaxWidth()) {
                    Text(p.quest.title, color = LvlColors.Muted, modifier = Modifier.weight(1f))
                    Text("${p.current} / ${p.quest.target}", color = LvlColors.Muted)
                }
            }
        }
    }
    Panel(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Essence charges", modifier = Modifier.weight(1f))
            Text("+${data.essenceEarned}", style = MaterialTheme.typography.titleLarge, color = LvlColors.Accent)
        }
        Text("Spent on gate runs from Phase 2. You have ${data.board?.essence ?: data.essenceEarned}.", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun GainRow(g: StatGain) {
    val levelUp = g.toLevel > g.fromLevel
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = "${g.stat.label} plus ${g.xp.toInt()} XP" + if (levelUp) ", level ${g.toLevel}" else ""
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(g.stat.name, style = MaterialTheme.typography.titleMedium, color = LvlColors.Accent, modifier = Modifier.width(64.dp))
        LinearProgressIndicator(
            progress = { g.progress.toFloat() },
            modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = if (levelUp) LvlColors.Gold else LvlColors.Accent,
            trackColor = LvlColors.Line,
            drawStopIndicator = {},
        )
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(88.dp)) {
            Text("+${g.xp.toInt().coerceAtLeast(1)}", style = MaterialTheme.typography.titleMedium)
            if (levelUp) Text("Lv ${g.fromLevel} → ${g.toLevel}", style = MaterialTheme.typography.labelSmall, color = LvlColors.Gold)
        }
    }
}

@Composable
private fun Summary(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)
    }
}
