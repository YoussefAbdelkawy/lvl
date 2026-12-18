package lvl.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.format.TextStyle

/** Weekday chips, Monday first. Screen readers hear the full day name. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayPicker(days: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit, modifier: Modifier = Modifier) {
    // Read through the configuration so day names follow a language change while the screen is open.
    val locale = LocalConfiguration.current.locales[0]
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DayOfWeek.entries.forEach { d ->
            FilterChip(
                selected = d in days,
                onClick = { onToggle(d) },
                label = { Text(d.getDisplayName(TextStyle.SHORT, locale)) },
                modifier = Modifier.semantics { contentDescription = d.getDisplayName(TextStyle.FULL, locale) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = LvlColors.Accent,
                    selectedLabelColor = LvlColors.Background,
                ),
            )
        }
    }
}
