package lvl.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * A plain line chart: x is time (any increasing number), y is the value. Labels show the lowest and highest value.
 * [describe] is read out by TalkBack instead of the drawing.
 */
@Composable
fun LineChart(
    points: List<Pair<Double, Double>>,
    label: (Double) -> String,
    describe: String,
    modifier: Modifier = Modifier,
    color: Color = LvlColors.Accent,
) {
    if (points.isEmpty()) return
    val minY = points.minOf { it.second }
    val maxY = points.maxOf { it.second }
    val minX = points.first().first
    val maxX = points.last().first
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            Text(label(maxY), style = MaterialTheme.typography.labelSmall, color = LvlColors.Muted)
        }
        Canvas(Modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = describe }) {
            val spanY = (maxY - minY).takeIf { it > 0 } ?: 1.0
            val spanX = (maxX - minX).takeIf { it > 0 } ?: 1.0
            fun at(p: Pair<Double, Double>) = Offset(
                x = if (points.size == 1) size.width / 2 else ((p.first - minX) / spanX * size.width).toFloat(),
                y = (size.height - (p.second - minY) / spanY * size.height * 0.9 - size.height * 0.05).toFloat(),
            )
            for (i in 0..3) {
                val y = size.height * i / 3
                drawLine(LvlColors.Line, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            }
            val path = Path()
            points.forEachIndexed { i, p -> at(p).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
            drawPath(path, color, style = Stroke(width = 3.dp.toPx()))
            points.forEach { drawCircle(color, 4.dp.toPx(), at(it)) }
        }
        Text(label(minY), style = MaterialTheme.typography.labelSmall, color = LvlColors.Muted)
    }
}
