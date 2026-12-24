package lvl.core.speech

import ai.moonshine.voice.JNI
import ai.moonshine.voice.Transcriber
import ai.moonshine.voice.TranscriptEvent
import android.Manifest
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.annotation.RequiresPermission
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Speech to text on the phone, with the small English model that ships inside the app. Nothing is recorded to disk or
 * sent anywhere. The microphone is only open between [start] and [stop]. Call [close] when done: it frees the model.
 */
class Dictation @Inject constructor(@param:ApplicationContext private val context: Context) {
    enum class State { IDLE, LOADING, LISTENING, FINISHING, FAILED }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(State.IDLE)
    private val _text = MutableStateFlow("")
    val state: StateFlow<State> = _state

    /** Everything heard since the last [start]. Words can still change while the speaker goes on. */
    val text: StateFlow<String> = _text

    private var engine: Transcriber? = null
    private val lines = LinkedHashMap<Long, String>()
    private var job: Job? = null
    @Volatile private var stopping = false

    /** Listens until [stop]. [terms] are words to expect; they make the model more likely to hear them right. */
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun start(terms: List<String>) {
        if (job?.isActive == true) return
        stopping = false
        _text.value = ""
        _state.value = State.LOADING
        job = scope.launch {
            _state.value = try {
                listen(engine ?: load().also { engine = it }, terms)
                State.IDLE
            } catch (e: Throwable) {
                // No native library for this phone, too little memory, or the microphone is taken.
                Log.w("Dictation", "Speech to text stopped", e)
                State.FAILED
            }
        }
    }

    /** Closes the microphone. The last words may take a moment more: wait for [awaitDone]. */
    fun stop() {
        stopping = true
    }

    suspend fun awaitDone() {
        job?.join()
    }

    fun close() {
        stopping = true
        val last = job
        scope.launch {
            last?.join()
            engine?.close()
            engine = null
        }
    }

    private fun load(): Transcriber {
        val files = context.assets.list(MODEL_DIR).orEmpty().associateWith { name ->
            context.assets.open("$MODEL_DIR/$name").use { it.readBytes() }
        }
        return Transcriber().apply {
            loadFromMemory(files, JNI.MOONSHINE_MODEL_ARCH_TINY_STREAMING)
            addListener { event ->
                if (event is TranscriptEvent.LineTextChanged) {
                    lines[event.line.id] = event.line.text.orEmpty().trim()
                    _text.value = lines.values.filter { it.isNotEmpty() }.joinToString(" ")
                }
            }
        }
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    private fun listen(engine: Transcriber, terms: List<String>) {
        lines.clear()
        engine.setKeyterms(terms.filter { ',' !in it })
        // Ten seconds of room, so nothing is lost while a slow phone is busy turning the last words into text.
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, SAMPLE_RATE * 2 * 10,
        )
        try {
            if (recorder.state != AudioRecord.STATE_INITIALIZED) throw IOException("The microphone isn't available")
            engine.start()
            recorder.startRecording()
            if (!stopping) _state.value = State.LISTENING
            val buffer = ShortArray(SAMPLE_RATE / 10)
            var heard = 0
            while (!stopping && heard < MAX_SECONDS * SAMPLE_RATE) {
                val n = recorder.read(buffer, 0, buffer.size)
                if (n < 0) throw IOException("Reading the microphone failed: $n")
                heard += n
                if (n > 0) engine.addAudio(FloatArray(n) { buffer[it] / 32768f }, SAMPLE_RATE)
            }
            _state.value = State.FINISHING
            recorder.stop()
            // What was said just before stopping is still in the recorder.
            while (true) {
                val n = recorder.read(buffer, 0, buffer.size, AudioRecord.READ_NON_BLOCKING)
                if (n <= 0) break
                engine.addAudio(FloatArray(n) { buffer[it] / 32768f }, SAMPLE_RATE)
            }
            engine.stop()
        } finally {
            recorder.release()
        }
    }

    private companion object {
        const val MODEL_DIR = "speech_model"
        const val SAMPLE_RATE = 16_000

        /** Nobody describes a workout for longer. A forgotten microphone switches itself off. */
        const val MAX_SECONDS = 180
    }
}
