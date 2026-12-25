package lvl.feature.train

import android.Manifest
import androidx.annotation.RequiresPermission
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import lvl.core.data.ExerciseRepository
import lvl.core.data.RoutineRepository
import lvl.core.data.Settings
import lvl.core.data.SettingsRepository
import lvl.core.model.PlannedExercise
import lvl.core.model.Routine
import lvl.core.model.RoutineDay
import lvl.core.speech.Dictation
import lvl.core.stats.DescribedExercise
import lvl.core.stats.Prescription
import lvl.core.stats.WorkoutText

/** The cards made from a description, and what was left out of them. */
@Serializable
data class Deck(val cards: List<DescribedExercise>, val ignored: List<String> = emptyList(), val opened: Boolean = false)

/** Pure edits on the deck, kept apart from the ViewModel so they are easy to test. */
object DeckEdits {
    fun Deck.editSets(i: Int, f: (Prescription) -> Prescription) = edit(i) { it.copy(sets = f(it.sets)) }

    fun Deck.remove(i: Int) = copy(cards = cards.filterIndexed { j, _ -> j != i })

    /** Puts another exercise on card [i] and keeps its sets. The old one becomes a suggestion, so a slip is easy to undo. */
    fun Deck.swap(i: Int, exerciseId: String) = edit(i) { c ->
        if (exerciseId == c.exerciseId) c.copy(sure = true)
        else c.copy(exerciseId = exerciseId, sure = true, alternatives = (listOfNotNull(c.exerciseId) + (c.alternatives - exerciseId)).distinct())
    }

    private fun Deck.edit(i: Int, f: (DescribedExercise) -> DescribedExercise) = copy(cards = cards.mapIndexed { j, c -> if (j == i) f(c) else c })
}

@HiltViewModel
class DescribeViewModel @Inject constructor(
    private val handle: SavedStateHandle,
    private val exercises: ExerciseRepository,
    private val routines: RoutineRepository,
    settingsRepo: SettingsRepository,
    private val dictation: Dictation,
) : ViewModel() {
    // Text and cards live in the saved state, so they survive the app being killed in the background.
    val text: StateFlow<String> = handle.getStateFlow(TEXT, "")
    private val deckJson: StateFlow<String?> = handle.getStateFlow(DECK, null)
    val deck: StateFlow<Deck?> = deckJson.map(::decode).stateIn(viewModelScope, SharingStarted.Eagerly, decode(deckJson.value))
    val nothingFound: StateFlow<Boolean> = handle.getStateFlow(NOTHING, false)
    val exerciseById = exercises.observeAll().map { all -> all.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val settings = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    val listening = dictation.state

    /** The text from before the microphone was tapped. Null once the user types again: from then on theirs counts. */
    private var typed: String? = null

    init {
        viewModelScope.launch {
            dictation.text.collect(::showHeard)
        }
    }

    private fun showHeard(heard: String) {
        val before = typed ?: return
        if (heard.isNotEmpty()) setText(if (before.isEmpty()) heard else "$before $heard")
    }

    fun type(value: String) {
        typed = null
        setText(value)
    }

    private fun setText(value: String) {
        handle[TEXT] = value
        handle[NOTHING] = false
    }

    /** Adds what is said to the end of the text. */
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun listen() {
        typed = text.value.trim()
        dictation.start(WorkoutText.SPOKEN_TERMS + exerciseById.value.values.filter { it.custom }.map { it.name })
    }

    fun stopListening() = dictation.stop()

    fun build() = viewModelScope.launch {
        dictation.stop()
        dictation.awaitDone()
        showHeard(dictation.text.value) // the collector above may not have run yet
        val library = exercises.all()
        val unit = settings.value.unit
        val said = text.value
        val found = withContext(Dispatchers.Default) { WorkoutText.parse(said, library, unit) }
        if (found.exercises.isEmpty()) handle[NOTHING] = true else setDeck(Deck(found.exercises, found.ignored))
    }

    fun openPack() = editDeck { it.copy(opened = true) }

    fun editDeck(f: (Deck) -> Deck) {
        val next = f(decode(deckJson.value) ?: return)
        setDeck(next.takeIf { it.cards.isNotEmpty() })
    }

    /** Back to the text, which is still there. */
    fun discardDeck() = setDeck(null)

    /** The cards as planned exercises. Cards without an exercise are left out. */
    fun plan(): List<PlannedExercise> {
        val rest = settings.value.effectiveRestSeconds
        return deck.value?.cards.orEmpty().mapNotNull { c -> exerciseById.value[c.exerciseId]?.let { c.sets.toPlan(it, rest) } }
    }

    /** Makes a routine with one day out of the cards. Like a template, the first routine becomes the active one. */
    fun saveAsRoutine(onCreated: (Long) -> Unit) = viewModelScope.launch {
        val day = RoutineDay(name = "Day 1", exercises = plan())
        val first = routines.observeAll().first().none { it.active }
        onCreated(routines.save(Routine(name = "New routine", days = listOf(day), active = first)))
    }

    override fun onCleared() = dictation.close()

    private fun setDeck(deck: Deck?) {
        handle[DECK] = deck?.let { Json.encodeToString(Deck.serializer(), it) }
    }

    private fun decode(json: String?): Deck? = json?.let { Json.decodeFromString(Deck.serializer(), it) }

    private companion object {
        const val TEXT = "text"
        const val DECK = "deck"
        const val NOTHING = "nothing"
    }
}
