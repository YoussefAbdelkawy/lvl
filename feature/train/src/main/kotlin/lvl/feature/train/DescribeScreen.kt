package lvl.feature.train

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import lvl.core.designsystem.ExerciseThumb
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.glow
import lvl.core.model.Exercise
import lvl.core.model.PlannedExercise
import lvl.core.model.Tracking
import lvl.core.model.WeightUnit
import lvl.core.speech.Dictation
import lvl.core.stats.DescribedExercise
import lvl.core.stats.Prescription
import lvl.feature.train.DeckEdits.editSets
import lvl.feature.train.DeckEdits.remove
import lvl.feature.train.DeckEdits.swap

/**
 * Describe a workout in your own words, then open it as a pack of cards. With [forNewRoutine] the cards become a new
 * routine; otherwise they go back to the day that opened this screen.
 */
@Composable
fun DescribeScreen(
    forNewRoutine: Boolean,
    pickedExercise: StateFlow<String?>,
    onPickExercise: () -> Unit,
    onPickConsumed: () -> Unit,
    onRoutineCreated: (Long) -> Unit,
    onPlanned: (List<PlannedExercise>) -> Unit,
    vm: DescribeViewModel = hiltViewModel(),
) {
    val deck by vm.deck.collectAsStateWithLifecycle()
    val picked by pickedExercise.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }

    LaunchedEffect(picked, deck != null) {
        val id = picked ?: return@LaunchedEffect
        val card = editing
        if (deck == null || card == null) return@LaunchedEffect
        vm.editDeck { it.swap(card, id) }
        onPickConsumed()
    }

    val d = deck
    when {
        d == null -> DescribeInput(vm)
        !d.opened -> {
            BackHandler { vm.discardDeck() }
            ExercisePack(d.cards.size, onOpened = vm::openPack)
        }
        else -> {
            BackHandler { vm.discardDeck() }
            OpenedDeck(
                d, vm,
                onEdit = { editing = it },
                onAdd = { if (forNewRoutine) vm.saveAsRoutine(onRoutineCreated) else onPlanned(vm.plan()) },
            )
        }
    }

    val byId by vm.exerciseById.collectAsStateWithLifecycle()
    val card = editing?.let { d?.cards?.getOrNull(it) }
    if (card != null) EditCardDialog(
        card = card,
        byId = byId,
        onSwap = { id -> vm.editDeck { it.swap(editing!!, id) } },
        onSearch = onPickExercise,
        onSets = { f -> vm.editDeck { it.editSets(editing!!, f) } },
        onRemove = { val i = editing!!; editing = null; vm.editDeck { it.remove(i) } },
        onDone = { editing = null },
    )
}

@Composable
private fun DescribeInput(vm: DescribeViewModel) {
    val context = LocalContext.current
    val text by vm.text.collectAsStateWithLifecycle()
    val nothingFound by vm.nothingFound.collectAsStateWithLifecycle()
    val state by vm.listening.collectAsStateWithLifecycle()
    var refused by rememberSaveable { mutableStateOf(false) }
    val askForMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refused = !granted
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.listen()
    }
    val busy = state == Dictation.State.LOADING || state == Dictation.State.LISTENING || state == Dictation.State.FINISHING
    // The microphone never stays open behind another app.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.stopListening() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Describe your workout", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            text, vm::type,
            label = { Text("Exercises and sets") },
            placeholder = { Text("Bench press 4 sets of 8, then squats and leg press, 3 sets each") },
            readOnly = busy, minLines = 5, modifier = Modifier.fillMaxWidth(),
        )
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MicButton(state) {
                if (busy) vm.stopListening()
                else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.listen()
                else askForMic.launch(Manifest.permission.RECORD_AUDIO)
            }
            Text(
                when {
                    state == Dictation.State.LOADING -> "Getting ready…"
                    state == Dictation.State.LISTENING -> "Listening. Tap to stop."
                    state == Dictation.State.FINISHING -> "Writing down the last words…"
                    state == Dictation.State.FAILED -> "Speaking isn't available right now. You can type, or use your keyboard's microphone."
                    refused -> "lvl can't use the microphone. Allow it in Android's app settings, or type instead."
                    else -> "Tap to speak in English. It's turned into text on your phone."
                },
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
            )
        }
        if (nothingFound) Text(
            "No exercises found in that. Name them the way you would in the gym, like “curls 3 sets of 12”.",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = LvlColors.Gold,
        )
        Button(vm::build, Modifier.fillMaxWidth(), enabled = text.isNotBlank()) { Text("Make my cards") }
    }
}

@Composable
private fun MicButton(state: Dictation.State, onClick: () -> Unit) {
    val on = state == Dictation.State.LISTENING
    val color = if (on) LvlColors.Red else LvlColors.Accent
    Surface(
        onClick, Modifier.size(72.dp).then(if (on) Modifier.glow(color, 36.dp) else Modifier),
        shape = CircleShape, color = LvlColors.Panel, border = BorderStroke(1.5.dp, color),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (state == Dictation.State.LOADING || state == Dictation.State.FINISHING) CircularProgressIndicator(Modifier.size(28.dp).semantics { contentDescription = "Working" })
            else Icon(MicIcon, if (on) "Stop listening" else "Speak your workout", Modifier.size(32.dp), tint = color)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OpenedDeck(deck: Deck, vm: DescribeViewModel, onEdit: (Int) -> Unit, onAdd: () -> Unit) {
    val byId by vm.exerciseById.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val pager = rememberPagerState { deck.cards.size }
    var revealed by rememberSaveable(stateSaver = listSaver<Set<Int>, Int>({ it.toList() }, { it.toSet() })) { mutableStateOf(emptySet()) }
    if (byId.isEmpty()) return // the library is still loading

    val faces = deck.cards.map { c ->
        val e = byId[c.exerciseId]
        CardFace(e, c.said, setsLine(c, e, settings.effectiveRestSeconds, settings.unit), c.sure && e != null)
    }
    val ready = faces.count { it.exercise != null }
    val open = faces.size - ready
    Column(Modifier.fillMaxSize()) {
        Text(
            "${pager.currentPage + 1} of ${faces.size}", Modifier.fillMaxWidth().padding(top = 12.dp),
            style = MaterialTheme.typography.titleMedium, color = LvlColors.Muted, textAlign = TextAlign.Center,
        )
        ExerciseCardDeck(faces, pager, revealed, { revealed = revealed + it }, onEdit, Modifier.fillMaxWidth().weight(1f))
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (open > 0) Text(
                if (open == 1) "1 card has no exercise yet, so it won't be added." else "$open cards have no exercise yet, so they won't be added.",
                color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall,
            )
            if (deck.ignored.isNotEmpty()) Text(
                "Left out: " + deck.ignored.joinToString { "“$it”" }, color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 2,
            )
            Button(onAdd, Modifier.fillMaxWidth(), enabled = ready > 0) { Text(if (ready == 1) "Add 1 exercise to my plan" else "Add $ready exercises to my plan") }
            TextButton(vm::discardDeck, Modifier.fillMaxWidth()) { Text("Change what I said") }
        }
    }
}

internal fun setsLine(card: DescribedExercise, e: Exercise?, rest: Int, unit: WeightUnit): String =
    if (e != null) setsSummary(card.sets.toPlan(e, rest), e.tracking, unit)
    else listOfNotNull(card.sets.sets?.let { "$it sets" }, card.sets.reps.firstOrNull()?.let { "$it reps" }).joinToString(" × ")

@Composable
private fun EditCardDialog(
    card: DescribedExercise,
    byId: Map<String, Exercise>,
    onSwap: (String) -> Unit,
    onSearch: () -> Unit,
    onSets: ((Prescription) -> Prescription) -> Unit,
    onRemove: () -> Unit,
    onDone: () -> Unit,
) {
    val exercise = byId[card.exerciseId]
    val others = card.alternatives.mapNotNull(byId::get).take(4)
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(exercise?.name ?: "Pick the exercise") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (exercise != null) {
                    val tracking = exercise.tracking
                    val sets = card.sets.setCount(tracking)
                    val amount = card.sets.amount(tracking)
                    val (label, step) = when (tracking) {
                        Tracking.WEIGHT_REPS, Tracking.REPS -> "Reps" to 1
                        Tracking.TIME -> "Seconds" to 5
                        Tracking.CARDIO -> "Minutes" to 5
                        Tracking.DISTANCE -> "Metres" to 10
                    }
                    Stepper("Sets", sets, 1, 20) { n -> onSets { it.copy(sets = n) } }
                    Stepper(label, amount, step, 999) { n -> onSets { it.withAmount(tracking, n) } }
                }
                if (others.isNotEmpty()) Text("Did you mean", Modifier.padding(top = 8.dp), color = LvlColors.Muted, style = MaterialTheme.typography.labelLarge)
                others.forEach { e ->
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { onSwap(e.id) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ExerciseThumb(e.id, e.name, size = 48.dp)
                        Text(e.name, Modifier.weight(1f), color = LvlColors.Accent)
                    }
                }
                OutlinedButton(onSearch, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Search all exercises") }
            }
        },
        confirmButton = { TextButton(onDone) { Text("Done") } },
        dismissButton = { TextButton(onRemove) { Text("Remove card", color = LvlColors.Red) } },
    )
}

@Composable
private fun Stepper(label: String, value: Int, step: Int, max: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f))
        OutlinedButton({ onChange((value - step).coerceAtLeast(1)) }, Modifier.semantics { contentDescription = "Fewer $label" }, enabled = value > 1) { Text("−") }
        Text("$value", Modifier.size(width = 40.dp, height = 28.dp), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        OutlinedButton({ onChange((value + step).coerceAtMost(max)) }, Modifier.semantics { contentDescription = "More $label" }, enabled = value < max) { Text("+") }
    }
}

/** Material's "mic" icon. It isn't in the small icon set the app uses, and the full set is several megabytes. */
private val MicIcon: ImageVector by lazy {
    ImageVector.Builder("Mic", 24.dp, 24.dp, 24f, 24f).addPath(
        addPathNodes(
            "M12,14c1.66,0 3,-1.34 3,-3V5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6C9,12.66 10.34,14 12,14z" +
                "M17,11c0,2.76 -2.24,5 -5,5s-5,-2.24 -5,-5H5c0,3.53 2.61,6.43 6,6.92V21h2v-3.08c3.39,-0.49 6,-3.39 6,-6.92H17z",
        ),
        fill = SolidColor(LvlColors.Text),
    ).build()
}
