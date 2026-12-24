package lvl.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import lvl.core.data.Settings
import lvl.core.data.SettingsRepository
import lvl.core.data.io.DataTransfer
import lvl.core.designsystem.DayPicker
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.Panel
import lvl.core.designsystem.SectionLabel
import lvl.core.model.WeightUnit
import lvl.core.stats.Profile
import lvl.core.stats.Sex
import java.time.LocalDate

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val data: DataTransfer,
) : ViewModel() {
    val state: StateFlow<Settings?> = settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun unit(u: WeightUnit) = viewModelScope.launch { settings.setUnit(u) }
    fun rest(seconds: Int?) = viewModelScope.launch { settings.setRestSeconds(seconds) }
    fun focus(on: Boolean) = viewModelScope.launch { settings.setFocusMode(on) }
    fun sound(on: Boolean) = viewModelScope.launch { settings.setSound(on) }
    fun music(on: Boolean) = viewModelScope.launch { settings.setMusic(on) }

    /** At least one training day stays selected: an empty week would turn every day into a rest day by accident. */
    fun toggleDay(d: DayOfWeek) = viewModelScope.launch {
        val days = settings.current().trainingDays
        val next = if (d in days) days - d else days + d
        if (next.isNotEmpty()) settings.setTrainingDays(next)
    }

    fun reminder(on: Boolean) = viewModelScope.launch { settings.setReminder(on, settings.current().reminderMinutes) }

    /** Moves the reminder by [delta] minutes, wrapping around midnight. */
    fun shiftReminder(delta: Int) = viewModelScope.launch {
        val s = settings.current()
        settings.setReminder(s.reminderOn, Math.floorMod(s.reminderMinutes + delta, 24 * 60))
    }

    /** Age as a birth year; the first tap from "not set" starts at 30. Kept between 13 and 100. */
    fun shiftAge(delta: Int) = viewModelScope.launch {
        val year = LocalDate.now().year
        val age = settings.current().birthYear?.let { year - it } ?: (Profile.ASSUMED_AGE - delta)
        settings.setBirthYear(year - (age + delta).coerceIn(13, 100))
    }
    fun clearAge() = viewModelScope.launch { settings.setBirthYear(null) }
    fun sex(sex: Sex?) = viewModelScope.launch { settings.setSex(sex) }

    fun deleteEverything(onDone: () -> Unit) = viewModelScope.launch {
        data.deleteEverything()
        onDone()
    }

    companion object {
        val REST_CHOICES = listOf(60, 90, 120, 180, 240)
        const val REMINDER_STEP = 30
    }
}

/** "17:30" for 1050 minutes after midnight. */
fun formatMinutes(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenData: () -> Unit,
    onOpenHealth: () -> Unit,
    onDeleted: () -> Unit,
    vm: SettingsViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val settings = s ?: return
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Back") }
            Text("Settings", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        }

        SectionLabel("Units")
        Panel(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WeightUnit.entries.forEach { u ->
                    Chip(if (u == WeightUnit.KG) "Kilograms (kg)" else "Pounds (lb)", settings.unit == u) { vm.unit(u) }
                }
            }
            Hint("Changes how weights show. Logged sets are stored in kg and never change.")
        }

        SectionLabel("Rest timer")
        Panel(Modifier.fillMaxWidth()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Mode default (${Settings.defaultRest(settings.mode)} s)", settings.restSeconds == null) { vm.rest(null) }
                SettingsViewModel.REST_CHOICES.forEach { sec -> Chip("$sec s", settings.restSeconds == sec) { vm.rest(sec) } }
            }
        }

        SectionLabel("Training days")
        Panel(Modifier.fillMaxWidth()) {
            DayPicker(settings.trainingDays, vm::toggleDay)
            Hint("Training days get a workout quest and the reminder. Other days get a rest-day quest. Routine days pinned to a weekday win.")
        }

        SectionLabel("Reminder")
        Panel(Modifier.fillMaxWidth()) {
            SwitchRow("Remind me on training days", settings.reminderOn, vm::reminder)
            if (settings.reminderOn) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ vm.shiftReminder(-SettingsViewModel.REMINDER_STEP) }) { Text("−30 min") }
                    Text(
                        formatMinutes(settings.reminderMinutes),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f).semantics { contentDescription = "Reminder time ${formatMinutes(settings.reminderMinutes)}" },
                    )
                    OutlinedButton({ vm.shiftReminder(SettingsViewModel.REMINDER_STEP) }) { Text("+30 min") }
                }
            }
            Hint("At most one a day, only if you haven't trained. After two ignored reminders it waits until Monday.")
        }

        SectionLabel("About you (optional)")
        Panel(Modifier.fillMaxWidth()) {
            val age = settings.birthYear?.let { LocalDate.now().year - it }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ vm.shiftAge(-1) }) { Text("−1") }
                Text(
                    age?.let { "Age $it" } ?: "Age not set",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).semantics { contentDescription = age?.let { "Age $it" } ?: "Age not set" },
                )
                OutlinedButton({ vm.shiftAge(1) }) { Text("+1") }
            }
            if (age != null) TextButton(vm::clearAge) { Text("Clear age") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Male", settings.sex == Sex.MALE) { vm.sex(Sex.MALE) }
                Chip("Female", settings.sex == Sex.FEMALE) { vm.sex(Sex.FEMALE) }
                Chip("Not set", settings.sex == null) { vm.sex(null) }
            }
            Hint("Used only to estimate your fitness from Health Connect (max heart rate and age-group fitness levels). Stays on this phone.")
        }

        SectionLabel("Focus mode")
        Panel(Modifier.fillMaxWidth()) {
            SwitchRow("Focus mode", settings.focusMode, vm::focus)
            Hint("A plain tracker: hides quests, Essence and rewards. Your stats keep growing in the background.")
        }

        SectionLabel("Gate sound")
        Panel(Modifier.fillMaxWidth()) {
            SwitchRow("Sound effects", settings.soundOn, vm::sound)
            SwitchRow("Music", settings.musicOn, vm::music)
        }

        SectionLabel("Your data")
        Panel(Modifier.fillMaxWidth()) {
            OutlinedButton(onOpenData, Modifier.fillMaxWidth()) { Text("Back up, export or import") }
            OutlinedButton(onOpenHealth, Modifier.fillMaxWidth()) { Text("Health Connect") }
            Hint("Everything stays on this phone. Nothing is sent anywhere.")
            TextButton(
                { confirmDelete = true },
                Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(contentColor = LvlColors.Red),
            ) { Text("Delete all data") }
        }

        SectionLabel("About")
        Panel(Modifier.fillMaxWidth()) {
            Text("lvl ${BuildInfo.VERSION}", style = MaterialTheme.typography.titleMedium)
            Hint("Free and open source under the AGPL-3.0. No ads, no account, no tracking.")
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete all data?") },
            text = {
                Text(
                    "This deletes every workout, routine, custom exercise, body measurement, quest and setting on this phone. " +
                        "It can't be undone. Make a backup first if you might want it back.",
                )
            },
            confirmButton = {
                TextButton(
                    { confirmDelete = false; vm.deleteEverything(onDeleted) },
                    colors = ButtonDefaults.textButtonColors(contentColor = LvlColors.Red),
                ) { Text("Delete everything") }
            },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Keep my data") } },
            containerColor = LvlColors.Panel,
        )
    }
}

/** Filled in by the app at start-up, so this module needs no BuildConfig of its own. */
object BuildInfo {
    var VERSION: String = ""
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LvlColors.Accent, selectedLabelColor = LvlColors.Background),
    )
}

/** The whole row toggles, so the target is big and a screen reader hears one switch with its label. */
@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Switch(
            checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = LvlColors.Accent, checkedThumbColor = LvlColors.Background),
        )
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)
