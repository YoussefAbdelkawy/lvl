package lvl.feature.train

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import lvl.core.data.BodyRepository
import lvl.core.data.Settings
import lvl.core.data.SettingsRepository
import lvl.core.designsystem.LineChart
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.Panel
import lvl.core.designsystem.SectionLabel
import lvl.core.designsystem.formatNumber
import lvl.core.model.BodyEntry
import lvl.core.model.BodyMetric

@HiltViewModel
class BodyViewModel @Inject constructor(private val body: BodyRepository, settings: SettingsRepository) : ViewModel() {
    val entries = body.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val settings = settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    fun log(metric: BodyMetric, shown: Double) = viewModelScope.launch { body.log(metric, metric.toStored(shown, settings.value.unit)) }
    fun delete(id: String) = viewModelScope.launch { body.delete(id) }
}

@Composable
fun BodyScreen(vm: BodyViewModel = hiltViewModel()) {
    val all by vm.entries.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var metricName by rememberSaveable { mutableStateOf(BodyMetric.BODYWEIGHT.name) }
    var logging by remember { mutableStateOf(false) }
    val metric = BodyMetric.valueOf(metricName)
    val unit = settings.unit
    val entries = all.filter { it.metric == metric }
    val unitLabel = metric.unitLabel(unit)
    fun shown(e: BodyEntry) = metric.toDisplay(e.value, unit)

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
                items(BodyMetric.entries) { m -> FilterChip(m == metric, { metricName = m.name }, { Text(m.label) }) }
            }
        }
        item {
            Panel(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Text(
                            entries.lastOrNull()?.let { "${formatNumber(Math.round(shown(it) * 10) / 10.0)} $unitLabel" } ?: "Nothing logged yet",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                    }
                    if (!logging) Button({ logging = true }) { Text("Log ${metric.label.lowercase()}") }
                }
                if (logging) {
                    var text by remember(metric) { mutableStateOf(entries.lastOrNull()?.let { formatNumber(Math.round(shown(it) * 10) / 10.0) }.orEmpty()) }
                    val value = text.replace(',', '.').toDoubleOrNull()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField("${metric.label} ($unitLabel)", text, Modifier.weight(1f), decimal = true) { text = it }
                        TextButton({ logging = false }) { Text("Cancel") }
                        Button({ value?.let { vm.log(metric, it) }; logging = false }, enabled = value != null && value > 0 && value < 1000) { Text("Save") }
                    }
                }
                if (entries.size >= 2) {
                    val change = shown(entries.last()) - shown(entries.first())
                    // Information only, no judgement: the arrow and colour stay neutral either way.
                    Text("${if (change >= 0) "+" else ""}${formatNumber(Math.round(change * 10) / 10.0)} $unitLabel since you started", color = LvlColors.Muted)
                    LineChart(
                        points = entries.map { it.at.toDouble() to shown(it) },
                        label = { "${formatNumber(Math.round(it * 10) / 10.0)} $unitLabel" },
                        describe = "${metric.label} over ${entries.size} entries, latest ${formatNumber(Math.round(shown(entries.last()) * 10) / 10.0)} $unitLabel",
                    )
                }
            }
        }
        if (entries.isNotEmpty()) item { SectionLabel("Entries") }
        items(entries.reversed(), key = { it.id }) { e ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Instant.ofEpochMilli(e.at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                    color = LvlColors.Muted, modifier = Modifier.weight(1f),
                )
                Text("${formatNumber(Math.round(shown(e) * 10) / 10.0)} $unitLabel")
                IconButton({ vm.delete(e.id) }) { Icon(Icons.Filled.Close, "Delete this entry") }
            }
        }
        item { Box(Modifier.padding(bottom = 24.dp)) }
    }

}
