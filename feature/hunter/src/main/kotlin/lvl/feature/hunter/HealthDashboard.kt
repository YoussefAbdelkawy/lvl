package lvl.feature.hunter

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.Panel
import lvl.core.designsystem.SectionLabel
import lvl.core.stats.BaseInput

/** A 270° gauge filled to [score] (0..1), with [content] in the middle. */
@Composable
fun ScoreRing(score: Double, size: Dp, stroke: Dp = 6.dp, color: Color = LvlColors.Accent, content: @Composable () -> Unit = {}) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val arc = Size(this.size.width - w, this.size.height - w)
            val topLeft = Offset(w / 2, w / 2)
            drawArc(LvlColors.Line, startAngle = 135f, sweepAngle = 270f, useCenter = false, topLeft = topLeft, size = arc, style = Stroke(w, cap = StrokeCap.Round))
            val sweep = (270 * score.coerceIn(0.0, 1.0)).toFloat()
            if (sweep > 0f) {
                drawArc(color, startAngle = 135f, sweepAngle = sweep, useCenter = false, topLeft = topLeft, size = arc, style = Stroke(w, cap = StrokeCap.Round))
            }
        }
        content()
    }
}

/** One reading as a tile: ring with the value inside, name, unit and what it means. */
@Composable
private fun HealthTile(input: BaseInput, modifier: Modifier = Modifier) {
    Panel(modifier.semantics(mergeDescendants = true) {
        contentDescription = "${input.name}: ${input.reading}. ${input.context}. Score ${(input.score * 100).roundToInt()} percent"
    }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            ScoreRing(input.score, 84.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(input.value, style = MaterialTheme.typography.titleLarge, color = LvlColors.Accent, maxLines = 1)
                    Text(input.unit, style = MaterialTheme.typography.labelSmall, color = LvlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(input.name.uppercase(), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
            Text(input.context, style = MaterialTheme.typography.labelSmall, color = LvlColors.Muted, textAlign = TextAlign.Center, maxLines = 3)
        }
    }
}

/**
 * The hunter's body readings from Health Connect as a grid of gauges. Each ring is how the reading compares with
 * people your age (or with the research), which is also what sets that stat's health base. Nothing shows without data.
 */
@Composable
fun HealthDashboard(inputs: List<BaseInput>, modifier: Modifier = Modifier) {
    if (inputs.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Body readings · last 30 days")
        inputs.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { HealthTile(it, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Text(
            "Rings show how each reading compares with people your age or with current research. They add a small base to STA, AGI, VIT and SENSE.",
            style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted,
        )
    }
}
