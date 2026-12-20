package lvl.feature.hunter

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import lvl.core.data.HunterRepository
import lvl.core.designsystem.GlowPanel
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.Panel
import lvl.core.designsystem.SectionLabel
import lvl.core.model.BodyGroup
import lvl.core.stats.BaseStat
import lvl.core.stats.HealthBase
import kotlin.math.roundToInt
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import lvl.core.stats.HunterState
import lvl.core.stats.Stat
import lvl.core.stats.StatValue

@HiltViewModel
class HunterViewModel @Inject constructor(hunter: HunterRepository) : ViewModel() {
    val state = hunter.observeState().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** What each build means, in the System's voice. */
internal fun buildBlurb(build: String) = when (build) {
    "Unawakened" -> "No training recorded. Log a set to awaken."
    "Vanguard" -> "Balanced across every stat. Ready for any gate."
    "Ironbreaker" -> "Raw strength leads. Armored enemies fear you."
    "Bulwark" -> "Vitality leads. Hard to bring down."
    "Striker" -> "Agility leads. Fast and precise."
    "Pathfinder" -> "Stamina leads. You outlast everything."
    "Seer" -> "Sense leads. You read enemies before they move."
    "Juggernaut" -> "Strength and vitality: a tank."
    "Windrunner" -> "Stamina and agility: a fast fighter."
    "Berserker" -> "Strength and agility: hits hard, moves fast."
    "Warden" -> "Vitality and stamina: holds the line for long."
    "Mystic" -> "Sense among your top stats: skills hit harder."
    else -> "A build of your own."
}

internal val statBlurb = mapOf(
    Stat.STR to "Heavy sets of 1–6 reps. Only logged lifts raise it",
    Stat.VIT to "Sets of 6–15 reps, with a base from HRV",
    Stat.AGI to "Explosive work, sprints, olympic lifts, cardio",
    Stat.STA to "Cardio, steps and resting heart rate",
    Stat.SENSE to "Mobility, core, active weeks, good sleep and HRV",
)

@Composable
fun HunterScreen(vm: HunterViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: return
    var open by rememberSaveable { mutableStateOf<Stat?>(null) }
    open?.let { StatBreakdownDialog(it, s) { open = null } }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionLabel("[ System ] Hunter status")
        GlowPanel(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("LEVEL", style = MaterialTheme.typography.labelMedium, color = LvlColors.Muted)
                    Text(s.level.toString(), style = MaterialTheme.typography.displayMedium, color = LvlColors.Accent)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("BUILD", style = MaterialTheme.typography.labelMedium, color = LvlColors.Muted)
                    Text(s.build, style = MaterialTheme.typography.headlineSmall)
                }
            }
            Text(buildBlurb(s.build), color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
        }
        RecoveryPanel(s.recovery)
        HealthDashboard(s.health)
        BodySection(s)
        SectionLabel("Stats")
        Stat.entries.forEach { stat -> StatRow(stat, s.stats.getValue(stat), s.form[stat] ?: 0.0, s.base[stat]) { open = stat } }
        Text(
            "Press and hold a stat to see how it's calculated.",
            style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted,
        )
        Text(
            "Stats never go down. Form compares your last 4 weeks with your best 4 weeks; it's there to inform, not to judge.",
            style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted,
        )
        if (s.base.isNotEmpty()) {
            Text(
                "Health data adds a small base to some stats. Training adds on top and counts far more.",
                style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted,
            )
        }
        Text("Active weeks: ${s.activeWeeks}", style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)
        Box(Modifier.height(16.dp))
    }
}

@Composable
private fun BodySection(s: HunterState) {
    SectionLabel("Body")
    Panel(Modifier.fillMaxWidth()) {
        BodyMap(s.groups.mapValues { it.value.level }, Modifier.fillMaxWidth())
        BodyGroup.entries.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { g ->
                    Column(Modifier.weight(1f)) {
                        Text(g.label, style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)
                        Text("Lv ${s.groups.getValue(g).level}", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatRow(stat: Stat, v: StatValue, form: Double, base: BaseStat?, onDetails: () -> Unit) {
    Panel(Modifier.fillMaxWidth().statDetails(onDetails).semantics(mergeDescendants = true) {
        contentDescription = "${stat.label} level ${v.level}, ${(v.progress * 100).toInt()} percent to the next level, form ${(form * 100).toInt()} percent" +
            (base?.let { ", health base from ${it.reasons.joinToString(", ")}" } ?: "")
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stat.name, style = MaterialTheme.typography.titleMedium, color = LvlColors.Accent, modifier = Modifier.width(64.dp))
            Column(Modifier.weight(1f)) {
                Text(statBlurb.getValue(stat), style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)
                if (base != null) {
                    Text(
                        "Health base +${HealthBase.xp(base.level).roundToInt()} XP · ${base.reasons.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall, color = LvlColors.Green,
                    )
                }
                LinearProgressIndicator(
                    progress = { v.progress.toFloat() },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = LvlColors.Accent,
                    trackColor = LvlColors.Line,
                    drawStopIndicator = {},
                )
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(72.dp)) {
                Text(v.level.toString(), style = MaterialTheme.typography.headlineSmall)
                Text("form ${(form * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = LvlColors.Muted)
            }
        }
    }
}

/** Tap or press and hold opens the stat's breakdown. */
@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.statDetails(onDetails: () -> Unit): Modifier =
    combinedClickable(onClickLabel = "Show how it's calculated", onLongClickLabel = "Show how it's calculated", onClick = onDetails, onLongClick = onDetails)
