package lvl.feature.hunter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import kotlin.math.roundToInt
import lvl.core.designsystem.GlowPanel
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.Panel
import lvl.core.stats.HunterState
import lvl.core.stats.RecoveryStatus
import lvl.core.stats.Stat

/**
 * The hunter at a glance, for the home screen: level, build and the five stats, each with today's buff or debuff.
 * The Hunter tab keeps the full view (body map, form).
 */
@Composable
fun HunterSummary(s: HunterState, modifier: Modifier = Modifier) {
    val mult = s.recovery.multipliers
    var open by rememberSaveable { mutableStateOf<Stat?>(null) }
    open?.let { StatBreakdownDialog(it, s) { open = null } }
    GlowPanel(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("[ SYSTEM ] HUNTER", style = MaterialTheme.typography.labelMedium, color = LvlColors.Muted)
                Text("Level ${s.level}", style = MaterialTheme.typography.headlineMedium, color = LvlColors.Accent)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("BUILD", style = MaterialTheme.typography.labelMedium, color = LvlColors.Muted)
                Text(s.build, style = MaterialTheme.typography.titleLarge)
            }
        }
        Stat.entries.forEach { stat ->
            val v = s.stats.getValue(stat)
            val pct = ((mult.getValue(stat) - 1.0) * 100).roundToInt()
            val today = when {
                pct > 0 -> "+$pct%"
                pct < 0 -> "$pct%"
                else -> ""
            }
            Row(
                Modifier.fillMaxWidth().statDetails { open = stat }.semantics(mergeDescendants = true) {
                    contentDescription = "${stat.label} level ${v.level}" + if (today.isNotEmpty()) ", $today today" else ""
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stat.name, style = MaterialTheme.typography.titleSmall, color = LvlColors.Accent, modifier = Modifier.width(56.dp))
                LinearProgressIndicator(
                    progress = { v.progress.toFloat() },
                    modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = LvlColors.Accent,
                    trackColor = LvlColors.Line,
                    drawStopIndicator = {},
                )
                Text(v.level.toString(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 12.dp).width(32.dp))
                Text(
                    today,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (pct >= 0) LvlColors.Green else LvlColors.Red,
                    modifier = Modifier.width(40.dp),
                )
            }
        }
    }
}

/**
 * Today's buffs and debuffs, with what caused them and what to do. Shows nothing without recovery data, so a
 * hunter without a watch sees no empty box.
 */
@Composable
fun RecoveryPanel(r: RecoveryStatus, modifier: Modifier = Modifier) {
    if (r.effects.isEmpty() && r.sleepMinutes == null && r.hrvMs == null && r.restingHr == null) return
    Panel(modifier.fillMaxWidth()) {
        Text("TODAY'S CONDITION", style = MaterialTheme.typography.labelMedium, color = LvlColors.Muted)
        val facts = listOfNotNull(
            r.sleepMinutes?.let { "Slept ${it / 60} h ${it % 60} min" },
            r.hrvMs?.let { ms -> "HRV ${ms.roundToInt()} ms" + (r.hrvZ?.let { z -> if (z >= 0) " (above your normal)" else " (below your normal)" } ?: "") },
            r.restingHr?.let { "Resting heart rate $it bpm" },
        )
        if (facts.isNotEmpty()) Text(facts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)
        if (r.effects.isEmpty()) {
            Text("No buffs or debuffs today. A normal day.", style = MaterialTheme.typography.bodyMedium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            r.effects.forEach { e ->
                fun pct(share: Double) = (share * 100).roundToInt().let { if (it > 0) "+$it%" else "$it%" }
                val m = r.modifiers(e)
                val shares = m.values.toSet()
                val mods = if (m.size == Stat.entries.size && shares.size == 1) "All stats ${pct(shares.first())}"
                else m.entries.joinToString(", ") { (stat, share) -> "${stat.name} ${pct(share)}" }
                Column(Modifier.semantics(mergeDescendants = true) {}) {
                    Text(
                        (if (e.buff) "BUFF · " else "DEBUFF · ") + e.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (e.buff) LvlColors.Green else LvlColors.Red,
                    )
                    Text(mods, style = MaterialTheme.typography.labelMedium)
                    Text(e.cause, style = MaterialTheme.typography.bodySmall)
                    Text(e.advice, style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)
                }
            }
        }
        val softened = ((1 - r.debuffScale) * 100).roundToInt()
        Text(
            "Buffs and debuffs last today only and change your stats in the Gates. They never cost XP. " +
                "Together they add at most +20% or take at most 15% from a stat." +
                if (softened > 0) " Your Stamina softens debuffs by $softened%." else "",
            style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted,
        )
    }
}
