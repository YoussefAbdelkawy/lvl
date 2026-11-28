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

@Composable
fun ExerciseLibraryScreen(
    onSelect: (String) -> Unit,
    onNewCustom: () -> Unit,
    vm: ExerciseLibraryViewModel = hiltViewModel(),
) {
    val query by vm.query.collectAsStateWithLifecycle()
    val group by vm.group.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()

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
                items(results, key = { it.id }) { e -> ExerciseRow(e) { onSelect(e.id) } }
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
}

@Composable
private fun ExerciseRow(e: Exercise, onClick: () -> Unit) {
    Panel(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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
