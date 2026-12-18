package lvl.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val PanelShape = RoundedCornerShape(12.dp)

/** A plain panel. Most content sits in these. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val inner: @Composable () -> Unit = {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
    val border = BorderStroke(1.dp, LvlColors.Line)
    if (onClick != null) {
        Surface(onClick, modifier, shape = PanelShape, color = LvlColors.Panel, border = border, content = inner)
    } else {
        Surface(modifier, shape = PanelShape, color = LvlColors.Panel, border = border, content = inner)
    }
}

/** The one glowing focus of a screen. Use at most once per screen. */
@Composable
fun GlowPanel(
    modifier: Modifier = Modifier,
    color: Color = LvlColors.Accent,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Panel(modifier.glow(color), onClick, content)
}

fun Modifier.glow(color: Color, radius: Dp = 12.dp): Modifier = drawBehind {
    val r = CornerRadius(radius.toPx())
    for (i in 1..4) {
        val spread = i * 3.dp.toPx()
        drawRoundRect(
            color = color.copy(alpha = 0.16f / i),
            topLeft = Offset(-spread, -spread),
            size = Size(size.width + spread * 2, size.height + spread * 2),
            cornerRadius = CornerRadius(r.x + spread),
            style = Stroke(width = 3.dp.toPx()),
        )
    }
    drawRoundRect(color = color, cornerRadius = r, style = Stroke(width = 1.5.dp.toPx()))
}

/** Small uppercase label above a section. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier.semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = LvlColors.Muted,
    )
}

/** Centered message for empty or not-yet-built screens. */
@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = LvlColors.Accent, textAlign = TextAlign.Center)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = LvlColors.Muted, textAlign = TextAlign.Center)
        }
    }
}
