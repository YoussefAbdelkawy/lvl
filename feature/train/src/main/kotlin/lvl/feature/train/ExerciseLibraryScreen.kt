package lvl.feature.train

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import lvl.core.data.ExerciseRepository
import lvl.core.designsystem.ExercisePreviewDialog
import lvl.core.designsystem.ExerciseThumb
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.Panel
import lvl.core.model.BodyGroup
import lvl.core.model.Exercise

@HiltViewModel
class ExerciseLibraryViewModel @Inject constructor(repo: ExerciseRepository) : ViewModel() {
    val query = MutableStateFlow("")
    val group = MutableStateFlow<BodyGroup?>(null)

    val results = combine(repo.observeAll(), query, group) { all, q, g -> filter(all, q, g) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    companion object {
        /** Every word of the query must appear in the name; the group matches primary muscles. */
        fun filter(all: List<Exercise>, query: String, group: BodyGroup?): List<Exercise> {
            val words = query.lowercase().split(' ').filter { it.isNotBlank() }
            return all.filter { e ->
                (group == null || e.primary.any { it.group == group }) &&
                    words.all { e.name.lowercase().contains(it) }
            }
        }
    }
}

/** The exercise list. With [picking], choosing one adds it to the plan or workout that opened this screen. */
@Composable
fun ExerciseLibraryScreen(
    picking: Boolean,
    onSelect: (String) -> Unit,
    onNewCustom: () -> Unit,
    vm: ExerciseLibraryViewModel = hiltViewModel(),
) {
    val query by vm.query.collectAsStateWithLifecycle()
    val group by vm.group.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    var previewId by rememberSaveable { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { vm.query.value = it },
                label = { Text("Search exercises") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                item { FilterChip(group == null, { vm.group.value = null }, { Text("All") }) }
                items(BodyGroup.entries) { g ->
                    FilterChip(group == g, { vm.group.value = if (group == g) null else g }, { Text(g.label) })
                }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(results, key = { it.id }) { e -> ExerciseRow(e, onPreview = { previewId = e.id }) { onSelect(e.id) } }
                item { Box(Modifier.padding(bottom = 88.dp)) }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onNewCustom,
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("Custom exercise") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    results.firstOrNull { it.id == previewId }?.let { e ->
        ExercisePreviewDialog(
            exerciseId = e.id, name = e.name, details = e.muscleSummary(),
            onDismiss = { previewId = null },
            confirm = if (picking) "Add" else "Details",
            onConfirm = { previewId = null; onSelect(e.id) },
        )
    }
}

@Composable
private fun ExerciseRow(e: Exercise, onPreview: () -> Unit, onClick: () -> Unit) {
    Panel(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ExerciseThumb(e.id, e.name, size = 72.dp, onClick = onPreview)
            Column(Modifier.weight(1f)) {
                Text(e.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    (e.primary.map { it.label } + e.equipment.label).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = LvlColors.Muted,
                )
            }
            Text(e.feeds.label, style = MaterialTheme.typography.labelMedium, color = LvlColors.Accent)
        }
    }
}

internal fun Exercise.muscleSummary(): String = listOfNotNull(
    "Main: " + primary.joinToString { it.label },
    secondary.takeIf { it.isNotEmpty() }?.let { s -> "Also: " + s.joinToString { it.label } },
    equipment.label,
).joinToString("\n")
