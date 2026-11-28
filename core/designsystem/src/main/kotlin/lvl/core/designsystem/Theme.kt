package lvl.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** "Style A": the dark System UI palette. */
object LvlColors {
    val Background = Color(0xFF070B14)
    val Panel = Color(0xFF0D1626)
    val Line = Color(0xFF1E3A5F)
    val Accent = Color(0xFF4FC3F7)
    val Text = Color(0xFFE6F1FF)
    val Muted = Color(0xFF8BA3C0)
    val Gold = Color(0xFFFFC857)
    val Red = Color(0xFFFF6B6B)
    val Green = Color(0xFF6EE7A8)
}

val Rajdhani = FontFamily(
    Font(R.font.rajdhani_regular, FontWeight.Normal),
    Font(R.font.rajdhani_medium, FontWeight.Medium),
    Font(R.font.rajdhani_semibold, FontWeight.SemiBold),
    Font(R.font.rajdhani_bold, FontWeight.Bold),
)

private fun inter(weight: Int) = Font(
    R.font.inter,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Inter = FontFamily(inter(400), inter(500), inter(600))

private val scheme = darkColorScheme(
    primary = LvlColors.Accent,
    onPrimary = LvlColors.Background,
    primaryContainer = LvlColors.Line,
    onPrimaryContainer = LvlColors.Accent,
    secondary = LvlColors.Gold,
    secondaryContainer = LvlColors.Line,
    onSecondaryContainer = LvlColors.Text,
    tertiaryContainer = LvlColors.Line,
    onTertiaryContainer = LvlColors.Green,
    onSecondary = LvlColors.Background,
    tertiary = LvlColors.Green,
    background = LvlColors.Background,
    onBackground = LvlColors.Text,
    surface = LvlColors.Panel,
    onSurface = LvlColors.Text,
    surfaceVariant = LvlColors.Panel,
    onSurfaceVariant = LvlColors.Muted,
    surfaceContainer = LvlColors.Panel,
    surfaceContainerHigh = LvlColors.Panel,
    surfaceContainerHighest = LvlColors.Line,
    surfaceContainerLow = LvlColors.Background,
    outline = LvlColors.Line,
    outlineVariant = LvlColors.Line,
    error = LvlColors.Red,
)

private fun heading(size: Int, weight: FontWeight = FontWeight.SemiBold) =
    TextStyle(fontFamily = Rajdhani, fontWeight = weight, fontSize = size.sp, letterSpacing = 0.5.sp)

private fun body(size: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Inter, fontWeight = weight, fontSize = size.sp)

private val typography = Typography(
    displayLarge = heading(48, FontWeight.Bold),
    displayMedium = heading(40, FontWeight.Bold),
    displaySmall = heading(32, FontWeight.Bold),
    headlineLarge = heading(30),
    headlineMedium = heading(26),
    headlineSmall = heading(22),
    titleLarge = heading(22),
    titleMedium = heading(18),
    titleSmall = heading(15),
    bodyLarge = body(16),
    bodyMedium = body(14),
    bodySmall = body(12),
    labelLarge = body(14, FontWeight.Medium),
    labelMedium = body(12, FontWeight.Medium),
    labelSmall = body(11, FontWeight.Medium),
)

@Composable
fun LvlTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
