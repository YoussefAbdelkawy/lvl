package lvl.feature.train

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lvl.core.data.Settings
import lvl.core.data.SettingsRepository
import lvl.core.data.io.DataTransfer
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.Panel
import lvl.core.designsystem.SectionLabel

@HiltViewModel
class DataViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transfer: DataTransfer,
    settings: SettingsRepository,
) : ViewModel() {
    val settings = settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    val message = MutableStateFlow<String?>(null)
    val busy = MutableStateFlow(false)

    private fun run(block: suspend () -> String) = viewModelScope.launch {
        busy.value = true
        message.value = try {
            block()
        } catch (e: IllegalArgumentException) {
            e.message
        } catch (e: java.io.IOException) {
            "Couldn't read or write that file."
        } finally {
            busy.value = false
        }
    }

    private suspend fun read(uri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: throw java.io.IOException()
    }

    private suspend fun write(uri: Uri, text: String) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } ?: throw java.io.IOException()
    }

    fun import(uri: Uri) = run {
        val r = transfer.import(read(uri), settings.value.unit)
        buildString {
            append("${r.source}: ${r.added} workout${if (r.added == 1) "" else "s"} imported")
            if (r.alreadyThere > 0) append(", ${r.alreadyThere} already here")
            if (r.skippedRows > 0) append(", ${r.skippedRows} unreadable row${if (r.skippedRows == 1) "" else "s"} skipped")
            append(".")
            if (r.newExercises.isNotEmpty()) append(" New custom exercises: ${r.newExercises.joinToString()}.")
        }
    }

    fun exportCsv(uri: Uri) = run { write(uri, transfer.exportCsv()); "Exported." }
    fun backup(uri: Uri) = run { write(uri, transfer.backup()); "Backup saved. Keep it somewhere safe, off this phone." }
    fun restore(uri: Uri) = run { transfer.restore(read(uri)); "Restored." }
}

@Composable
fun DataScreen(vm: DataViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    val today = LocalDate.now().toString()

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::import) }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(vm::exportCsv) }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(vm::backup) }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoreUri = it }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Your data", style = MaterialTheme.typography.headlineSmall)
        Text("Everything stays on this phone. These files are the only way it leaves, and only when you choose.", color = LvlColors.Muted)
        message?.let { Panel(Modifier.fillMaxWidth()) { Text(it) } }

        SectionLabel("Bring your history")
        Panel(Modifier.fillMaxWidth()) {
            Text("Import from Strong or Hevy", style = MaterialTheme.typography.titleMedium)
            Text(
                "In the other app, export your workouts as CSV, then pick the file here. " +
                    "Weights without a unit are read as ${settings.unit.label}. Importing the same file twice adds nothing.",
                color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton({ importer.launch(arrayOf("text/*", "application/csv", "application/octet-stream")) }, enabled = !busy) { Text("Choose a CSV file") }
        }

        SectionLabel("Take it with you")
        Panel(Modifier.fillMaxWidth()) {
            Text("Export as CSV", style = MaterialTheme.typography.titleMedium)
            Text("One row per set, in kilograms. Opens in any spreadsheet.", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
            OutlinedButton({ csv.launch("lvl-workouts-$today.csv") }, enabled = !busy) { Text("Export CSV") }
        }
        Panel(Modifier.fillMaxWidth()) {
            Text("Full backup (JSON)", style = MaterialTheme.typography.titleMedium)
            Text("Workouts, body entries, routines, custom exercises and settings in one file.", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
            OutlinedButton({ backup.launch("lvl-backup-$today.json") }, enabled = !busy) { Text("Save a backup") }
            OutlinedButton({ restore.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }, enabled = !busy) { Text("Restore a backup") }
        }
    }

    restoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text("Replace everything with this backup?") },
            text = { Text("Your current workouts, routines and settings on this phone are replaced by the backup's. A workout in progress is lost.") },
            confirmButton = { TextButton({ restoreUri = null; vm.restore(uri) }) { Text("Restore", color = LvlColors.Red) } },
            dismissButton = { TextButton({ restoreUri = null }) { Text("Cancel") } },
        )
    }
}
