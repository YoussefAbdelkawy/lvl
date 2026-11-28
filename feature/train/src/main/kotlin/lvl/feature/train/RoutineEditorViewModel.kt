package lvl.feature.train

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import lvl.core.data.ExerciseRepository
import lvl.core.data.RoutineRepository
import lvl.core.data.Settings
import lvl.core.data.SettingsRepository
import lvl.core.model.Exercise
import lvl.core.model.PlannedExercise
import lvl.core.model.PlannedSet
import lvl.core.model.Routine
import lvl.core.model.RoutineDay
import lvl.core.model.SetType
import lvl.core.model.Tracking

/** Pure edits on a routine, kept apart from the ViewModel so they are easy to test. */
object RoutineEdits {
    fun <T> List<T>.move(from: Int, by: Int): List<T> {
        val to = from + by
        if (to !in indices) return this
        return toMutableList().apply { add(to, removeAt(from)) }
    }

    fun Routine.editDay(i: Int, f: (RoutineDay) -> RoutineDay) = copy(days = days.mapIndexed { j, d -> if (j == i) f(d) else d })

    fun RoutineDay.editExercise(i: Int, f: (PlannedExercise) -> PlannedExercise) =
        copy(exercises = exercises.mapIndexed { j, e -> if (j == i) f(e) else e })

    fun RoutineDay.toggleWeekday(d: DayOfWeek) = copy(weekdays = if (d in weekdays) weekdays - d else weekdays + d)

    /** Links exercise [i] to the one above it, or unlinks it. Groups are renumbered so they stay small and stable. */
    fun RoutineDay.toggleSuperset(i: Int): RoutineDay {
        if (i == 0) return this
        val list = exercises.toMutableList()
        val prev = list[i - 1]
        val cur = list[i]
        list[i] = if (cur.supersetGroup != null && cur.supersetGroup == prev.supersetGroup) cur.copy(supersetGroup = null)
        else {
            val group = prev.supersetGroup ?: ((list.mapNotNull { it.supersetGroup }.maxOrNull() ?: 0) + 1)
            list[i - 1] = prev.copy(supersetGroup = group)
            cur.copy(supersetGroup = group)
        }
        // A group of one is no superset.
        val counts = list.groupingBy { it.supersetGroup }.eachCount()
        return copy(exercises = list.map { if (it.supersetGroup != null && counts[it.supersetGroup] == 1) it.copy(supersetGroup = null) else it })
    }

    fun newPlanned(e: Exercise, restSeconds: Int): PlannedExercise {
        val set = when (e.tracking) {
            Tracking.TIME -> PlannedSet(seconds = 45)
            Tracking.CARDIO -> PlannedSet(seconds = 20 * 60)
            Tracking.DISTANCE -> PlannedSet(meters = 40)
            else -> PlannedSet(reps = 10)
        }
        val count = if (e.tracking == Tracking.CARDIO) 1 else 3
        return PlannedExercise(e.id, List(count) { set }, restSeconds = if (e.tracking == Tracking.CARDIO) 0 else restSeconds)
    }

    fun PlannedExercise.addSet() = copy(sets = sets + (sets.lastOrNull()?.copy(type = SetType.WORKING) ?: PlannedSet(reps = 10)))

    fun SetType.next() = SetType.entries[(ordinal + 1) % SetType.entries.size]
}

@HiltViewModel
class RoutineEditorViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val routines: RoutineRepository,
    exercises: ExerciseRepository,
    settingsRepo: SettingsRepository,
) : ViewModel() {
    private val id: Long = checkNotNull(handle["id"])
    val routine = MutableStateFlow<Routine?>(null)
    val exerciseById = exercises.observeAll().map { all -> all.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val settings = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    private var saving: Job? = null

    init {
        viewModelScope.launch { routine.value = routines.get(id) }
    }

    /** Applies an edit and saves it right away: edits survive the app being killed. */
    fun edit(f: (Routine) -> Routine) {
        val next = routine.value?.let(f) ?: return
        routine.value = next
        val previous = saving
        saving = viewModelScope.launch { previous?.join(); routines.save(next) }
    }

    fun addExercise(dayIndex: Int, exerciseId: String) {
        val e = exerciseById.value[exerciseId] ?: return
        edit { r ->
            with(RoutineEdits) {
                r.editDay(dayIndex) { it.copy(exercises = it.exercises + newPlanned(e, settings.value.effectiveRestSeconds)) }
            }
        }
    }

    fun makeActive() = viewModelScope.launch { routines.setActive(id); routine.value = routine.value?.copy(active = true) }

    fun delete(onDeleted: () -> Unit) = viewModelScope.launch {
        saving?.join()
        routines.delete(id)
        onDeleted()
    }
}
