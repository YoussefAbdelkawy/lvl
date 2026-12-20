package lvl.feature.hunter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import lvl.core.designsystem.LvlColors
import lvl.core.stats.HealthBase
import lvl.core.stats.HunterState
import lvl.core.stats.Stat

private fun pct(x: Double) = "${(x * 100).roundToInt()}%"
private fun one(x: Double) = "%.1f".format(x)

/**
 * How one stat is calculated: the training part, then each health reading with its score, weight and source.
 * Opened by long-pressing a stat on Home or the Hunter tab.
 */
@Composable
fun StatBreakdownDialog(stat: Stat, s: HunterState, onDismiss: () -> Unit) {
    val total = s.stats.getValue(stat)
    val training = s.training[stat]
    val base = s.base[stat]
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${stat.name} · ${stat.label} · Lv ${total.level}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("TRAINING", style = MaterialTheme.typography.labelMedium, color = LvlColors.Accent)
                Text(
                    training?.let { "Lv ${it.level} from ${it.xp.roundToInt()} XP" } ?: "Lv ${total.level}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(statBlurb.getValue(stat), style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)

                Text("HEALTH BASE", style = MaterialTheme.typography.labelMedium, color = LvlColors.Accent)
                if (base == null) {
                    Text(
                        if (stat == Stat.STR) "No health reading measures strength, so only logged lifts raise STR."
                        else "No Health Connect data for this stat yet. Connect a watch in Settings, then Health Connect. Training works the same without it.",
                        style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted,
                    )
                } else {
                    Text(
                        "+${HealthBase.xp(base.level).roundToInt()} XP (Lv ${one(base.level)} of ${HealthBase.MAX_LEVEL.toInt()} on its own)",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    base.inputs.forEach { input ->
                        Column {
                            Text(input.name, style = MaterialTheme.typography.titleSmall)
                            Text(input.reading, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Score ${pct(input.score)} × weight ${pct(input.weight / base.inputs.sumOf { it.weight })} = Lv +${one(base.levelsFrom(input))}",
                                style = MaterialTheme.typography.labelSmall, color = LvlColors.Green,
                            )
                            Text(input.source, style = MaterialTheme.typography.labelSmall, color = LvlColors.Muted)
                        }
                    }
                    base.notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = LvlColors.Gold) }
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
