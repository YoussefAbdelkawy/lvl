package lvl.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import java.time.format.TextStyle
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import lvl.core.data.RoutineRepository
import lvl.core.data.Settings
import lvl.core.data.SettingsRepository
import lvl.core.data.StarterRoutine
import lvl.core.data.StarterRoutines
import lvl.core.designsystem.GlowPanel
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.Panel
import lvl.core.model.AthleteMode
import lvl.core.model.WeightUnit

enum class Experience(val label: String, val blurb: String) {
    NEW("New to lifting", "Under a year of regular training"),
    SOME("Some experience", "One to three years"),
    VETERAN("Veteran", "Three years or more"),
}

data class OnboardingState(
    val step: Int = 0,
    val mode: AthleteMode = AthleteMode.LIFTER,
    val experience: Experience = Experience.NEW,
    val days: Set<DayOfWeek> = Settings.DEFAULT_DAYS,
    val unit: WeightUnit = WeightUnit.KG,
) {
    /** Starter splits for this mode, a full-body start first for new lifters, the ones matching the day count next. */
    val suggestions: List<StarterRoutine>
        get() = StarterRoutines.suggestedFor(mode).sortedWith(
            compareBy<StarterRoutine> { if (experience == Experience.NEW && it.key == "full-body") 0 else 1 }
                .thenBy { if (it.daysPerWeek == days.size) 0 else 1 },
        )

    companion object {
        const val STEPS = 5
    }
}

/** What to open once onboarding is done. */
enum class OnboardingExit { TODAY, IMPORT }

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val routines: RoutineRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(OnboardingState())
    val state = _state.asStateFlow()

    fun next() = _state.update { it.copy(step = (it.step + 1).coerceAtMost(OnboardingState.STEPS - 1)) }
    fun back() = _state.update { it.copy(step = (it.step - 1).coerceAtLeast(0)) }
    fun mode(m: AthleteMode) = _state.update { it.copy(mode = m) }
    fun experience(e: Experience) = _state.update { it.copy(experience = e) }
    fun unit(u: WeightUnit) = _state.update { it.copy(unit = u) }
    fun toggleDay(d: DayOfWeek) = _state.update { s ->
        val days = if (d in s.days) s.days - d else s.days + d
        s.copy(days = days.ifEmpty { s.days })
    }

    /**
     * Saves the choices. A starter split becomes the active routine; when its day count matches the chosen days,
     * its days are pinned to them in order, else it runs as a rotation.
     */
    fun finish(starter: StarterRoutine?, exit: OnboardingExit, onDone: (OnboardingExit) -> Unit) = viewModelScope.launch {
        val s = _state.value
        settings.setMode(s.mode)
        settings.setUnit(s.unit)
        settings.setTrainingDays(s.days)
        if (starter != null) {
            val days = s.days.sorted()
            val r = starter.routine
            val pinned = if (r.days.size == days.size) r.days.mapIndexed { i, d -> d.copy(weekdays = setOf(days[i])) }
            else r.days.map { it.copy(weekdays = emptySet()) }
            routines.save(r.copy(active = true, days = pinned))
        }
        settings.setOnboarded(true)
        onDone(exit)
    }
}

/**
 * First launch, under two minutes: what you train for, experience, training days, units, then a starter split
 * (or an import from Strong or Hevy, or nothing). Every choice can be changed later in Settings or Train.
 */
@Composable
fun OnboardingScreen(onFinished: (OnboardingExit) -> Unit, vm: OnboardingViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LinearProgressIndicator(
            progress = { (s.step + 1f) / OnboardingState.STEPS },
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Step ${s.step + 1} of ${OnboardingState.STEPS}" },
            color = LvlColors.Accent, trackColor = LvlColors.Line, drawStopIndicator = {},
        )
        when (s.step) {
            0 -> Step("[ SYSTEM ] A NEW HUNTER", "What do you train for?", "This only changes suggestions and defaults. You can do anything in any mode.") {
                AthleteMode.entries.forEach { m -> Choice(m.label, m.blurb, s.mode == m) { vm.mode(m) } }
            }
            1 -> Step("EXPERIENCE", "How long have you been training?", "It picks a sensible first split. Your stats always start from your own numbers.") {
                Experience.entries.forEach { e -> Choice(e.label, e.blurb, s.experience == e) { vm.experience(e) } }
            }
            2 -> Step("TRAINING DAYS", "Which days do you plan to train?", "Rest-day quests and reminders follow these. Change them any time.") {
                DayPicker(s.days, vm::toggleDay)
                Text("${s.days.size} days a week", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
            3 -> Step("UNITS", "Kilograms or pounds?", "Everything is stored exactly, so switching later loses nothing.") {
                WeightUnit.entries.forEach { u -> Choice(if (u == WeightUnit.KG) "Kilograms (kg)" else "Pounds (lb)", null, s.unit == u) { vm.unit(u) } }
            }
            else -> Step("FIRST ROUTINE", "Pick a starting split", "Edit it freely later, or build your own in Train.") {
                s.suggestions.take(3).forEachIndexed { i, r ->
                    val panel: @Composable (Modifier) -> Unit = { mod ->
                        Column(mod) {
                            Text(r.routine.name, style = MaterialTheme.typography.titleMedium)
                            Text("${r.daysPerWeek} days a week · ${r.blurb}", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    val onPick = { vm.finish(r, OnboardingExit.TODAY, onFinished); Unit }
                    if (i == 0) GlowPanel(Modifier.fillMaxWidth(), onClick = onPick) { panel(Modifier) }
                    else Panel(Modifier.fillMaxWidth(), onClick = onPick) { panel(Modifier) }
                }
                OutlinedButton({ vm.finish(null, OnboardingExit.IMPORT, onFinished) }, Modifier.fillMaxWidth()) {
                    Text("Import my history from Strong or Hevy")
                }
                TextButton({ vm.finish(null, OnboardingExit.TODAY, onFinished) }, Modifier.fillMaxWidth()) {
                    Text("Skip, I'll start with an empty workout")
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (s.step > 0) OutlinedButton(vm::back, Modifier.weight(1f)) { Text("Back") }
            if (s.step < OnboardingState.STEPS - 1) Button(vm::next, Modifier.weight(1f)) { Text("Next") }
        }
    }
}

@Composable
private fun Step(eyebrow: String, title: String, hint: String, content: @Composable ColumnScope.() -> Unit) {
    Text(eyebrow, style = MaterialTheme.typography.labelLarge, color = LvlColors.Accent)
    Text(title, style = MaterialTheme.typography.headlineMedium)
    Text(hint, style = MaterialTheme.typography.bodyMedium, color = LvlColors.Muted)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun Choice(label: String, blurb: String?, selected: Boolean, onClick: () -> Unit) {
    Panel(
        Modifier.fillMaxWidth().semantics {
            this.selected = selected
            role = Role.RadioButton
        },
        onClick = onClick,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = if (selected) LvlColors.Accent else LvlColors.Text)
        if (blurb != null) Text(blurb, style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayPicker(days: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit) {
    // Read through the configuration so day names follow a language change while the screen is open.
    val locale = LocalConfiguration.current.locales[0]
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
