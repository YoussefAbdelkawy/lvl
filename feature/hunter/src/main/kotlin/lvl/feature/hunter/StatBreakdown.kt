package lvl.feature.hunter

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import lvl.core.designsystem.LvlColors
import lvl.core.stats.HealthBase
import lvl.core.stats.HunterState
import lvl.core.stats.Stat

private fun one(x: Double) = "%.1f".format(x)

@Composable
private fun Legend(color: Color, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelMedium, color = LvlColors.Muted)
        Text(value, style = MaterialTheme.typography.labelMedium)
    }
}

/**
 * How one stat is calculated, at a glance: a bar splitting its XP into training and health, then a ring per health
 * reading with its weight and the levels it adds. Opened by tapping or holding a stat on Home or the Hunter tab.
 */
@Composable
fun StatBreakdownDialog(stat: Stat, s: HunterState, onDismiss: () -> Unit) {
    val total = s.stats.getValue(stat)
    val trainingXp = s.training[stat]?.xp ?: total.xp
    val base = s.base[stat]
    val healthXp = base?.let { HealthBase.xp(it.level) } ?: 0.0
    val sum = (trainingXp + healthXp).takeIf { it > 0 } ?: 1.0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stat.label.uppercase(), style = MaterialTheme.typography.labelMedium, color = LvlColors.Muted)
                    Text(stat.name, style = MaterialTheme.typography.headlineSmall, color = LvlColors.Accent)
                }
                ScoreRing(total.progress, 64.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Lv", style = MaterialTheme.typography.labelSmall, color = LvlColors.Muted)
                        Text("${total.level}", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Where the XP comes from.
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = "Training ${trainingXp.roundToInt()} XP, health ${healthXp.roundToInt()} XP"
                    },
                ) {
                    Text("WHERE YOUR XP COMES FROM", style = MaterialTheme.typography.labelMedium, color = LvlColors.Muted)
                    Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(LvlColors.Line)) {
                        val t = (trainingXp / sum).toFloat()
                        val h = (healthXp / sum).toFloat()
                        if (t > 0f) Box(Modifier.weight(t).fillMaxHeight().background(LvlColors.Accent))
                        if (h > 0f) Box(Modifier.weight(h).fillMaxHeight().background(LvlColors.Green))
                        if (t + h == 0f) Box(Modifier.weight(1f))
                    }
                    Legend(LvlColors.Accent, "TRAINING", "${trainingXp.roundToInt()} XP")
                    Legend(LvlColors.Green, "HEALTH", "${healthXp.roundToInt()} XP")
                    Text(statBlurb.getValue(stat), style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)
                }

                if (base == null) {
                    Text(
                        if (stat == Stat.STR) "No health reading measures strength, so only logged lifts raise STR."
                        else "No Health Connect data for this stat yet. Connect a watch in Settings, then Health Connect. Training works the same without it.",
                        style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted,
                    )
                } else {
                    Text(
                        "HEALTH BASE · LV ${one(base.level)} OF ${HealthBase.MAX_LEVEL.toInt()}",
                        style = MaterialTheme.typography.labelMedium, color = LvlColors.Muted,
                    )
                    val weights = base.inputs.sumOf { it.weight }
                    base.inputs.forEach { input ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.semantics(mergeDescendants = true) {},
                        ) {
                            ScoreRing(input.score, 56.dp, stroke = 5.dp, color = LvlColors.Green) {
                                Text("${(input.score * 100).roundToInt()}", style = MaterialTheme.typography.titleSmall)
                            }
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(input.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    Text("+${one(base.levelsFrom(input))} Lv", style = MaterialTheme.typography.labelMedium, color = LvlColors.Green)
                                }
                                Text("${input.reading} · ${(input.weight / weights * 100).roundToInt()}% of the base", style = MaterialTheme.typography.bodySmall)
                                Text(input.context, style = MaterialTheme.typography.labelSmall, color = LvlColors.Muted)
                                Text(input.source, style = MaterialTheme.typography.labelSmall, color = LvlColors.Muted.copy(alpha = 0.7f))
                            }
                        }
                    }
                    base.notes.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = LvlColors.Gold) }
                    Text(
                        "Your best 30 days of readings set the base, so it never goes down. It's a small top-up: training counts far more and decides your build.",
                        style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted,
                    )
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Close") } },
        containerColor = LvlColors.Panel,
    )
}
