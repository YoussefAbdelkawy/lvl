package lvl.feature.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import lvl.core.data.ActiveSession
import lvl.core.data.ExerciseRepository
import lvl.core.data.SessionRepository
import lvl.core.data.Settings
import lvl.core.data.SettingsRepository
import lvl.core.model.Exercise
import lvl.core.model.Equipment
import lvl.core.model.SetType
import lvl.core.model.Tracking
import lvl.core.model.WorkoutSet
import lvl.core.stats.Plates
import lvl.core.stats.Swaps

sealed interface SessionState {
    data object Loading : SessionState
    data object None : SessionState
    data class Open(val session: ActiveSession) : SessionState
}

@HiltViewModel
class SessionViewModel @Inject constructor(
    private val sessions: SessionRepository,
    private val exercises: ExerciseRepository,
    settingsRepo: SettingsRepository,
) : ViewModel() {
    val state = sessions.observeActive()
        .map { if (it == null) SessionState.None else SessionState.Open(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionState.Loading)

    val library = exercises.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val byId = library.map { list -> list.associateBy { it.id } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val settings = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    /** The set whose steppers are open, if any. */
    val editing = MutableStateFlow<String?>(null)

    private val prs = Channel<Unit>(Channel.CONFLATED)
    /** One event per new PR, for the vibration. */
    val prEvents = prs.receiveAsFlow()

    /**
     * Ticks or unticks a set. A weighted set with no weight yet (a first-ever session) opens the steppers
     * instead, starting from the empty bar for barbell lifts: a set logged without a weight would be useless later.
     */
    fun toggle(set: WorkoutSet, done: Boolean = set.done) = viewModelScope.launch {
        val setId = set.id
        val ex = byId.value[set.exerciseId]
        if (!done && set.weightKg == null && ex?.tracking == Tracking.WEIGHT_REPS) {
            val unit = settings.value.unit
            val start = if (ex.equipment == Equipment.BARBELL) unit.toKg(Plates.BAR.getValue(unit)) else 0.0
            sessions.updateSet(setId, weightKg = start)
            editing.value = setId
            return@launch
        }
        if (done) {
            sessions.unlogSet(setId)
        } else {
            val r = sessions.logSet(setId)
            if (r.isPr) prs.trySend(Unit)
            if (editing.value == setId) editing.value = null
        }
    }

    fun update(setId: String, reps: Int? = null, weightKg: Double? = null, seconds: Int? = null, meters: Int? = null) =
        viewModelScope.launch { sessions.updateSet(setId, reps, weightKg, seconds, meters) }

    fun cycleType(setId: String, current: SetType) = viewModelScope.launch {
        sessions.setType(setId, SetType.entries[(current.ordinal + 1) % SetType.entries.size])
    }

    fun addSet(workoutId: String, slot: Int) = viewModelScope.launch { sessions.addSet(workoutId, slot) }
    fun removeSet(setId: String) = viewModelScope.launch { sessions.removeSet(setId) }
    fun addWarmups(workoutId: String, slot: Int) = viewModelScope.launch { sessions.addWarmups(workoutId, slot, settings.value.unit) }

    fun alternatives(exerciseId: String): List<Exercise> =
        byId.value[exerciseId]?.let { Swaps.alternatives(it, library.value) }.orEmpty()

    fun swap(workoutId: String, slot: Int, to: Exercise) = viewModelScope.launch { sessions.swap(workoutId, slot, to, settings.value.unit) }

    fun addExercise(workoutId: String, exerciseId: String) = viewModelScope.launch {
        byId.value[exerciseId]?.let { sessions.addExercise(workoutId, it, settings.value.effectiveRestSeconds) }
    }

    fun changeRest(workoutId: String, endsAt: Long?) = viewModelScope.launch { sessions.setRest(workoutId, endsAt) }

    fun finish(workoutId: String, onDone: (String?) -> Unit) = viewModelScope.launch {
        onDone(if (sessions.finish(workoutId)) workoutId else null)
    }

    fun discard(workoutId: String, onDone: () -> Unit) = viewModelScope.launch {
        sessions.discard(workoutId)
        onDone()
    }
}
