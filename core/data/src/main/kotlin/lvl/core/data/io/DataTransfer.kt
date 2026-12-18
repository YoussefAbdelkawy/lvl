package lvl.core.data.io

import androidx.room.withTransaction
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import lvl.core.data.Event
import lvl.core.data.EventLog
import lvl.core.data.ExerciseRepository
import lvl.core.data.HistoryRepository
import lvl.core.data.SettingsRepository
import lvl.core.data.db.EventEntity
import lvl.core.data.db.ExerciseDao
import lvl.core.data.db.ExerciseEntity
import lvl.core.data.db.LvlDatabase
import lvl.core.data.db.RoutineDao
import lvl.core.data.db.RoutineDayEntity
import lvl.core.data.db.RoutineEntity
import lvl.core.data.db.SessionDao
import lvl.core.model.AthleteMode
import lvl.core.model.Exercise
import lvl.core.model.StatFeed
import lvl.core.model.Tracking
import lvl.core.model.WeightUnit
import lvl.core.model.WorkoutSource

data class ImportReport(
    val source: String,
    val added: Int,
    val alreadyThere: Int,
    val skippedRows: Int,
    val newExercises: List<String>,
)

@Serializable
data class Backup(
    val app: String,
    val version: Int,
    val exportedAt: Long,
    val events: List<BackupEvent>,
    val routines: List<BackupRoutine>,
    val customExercises: List<ExerciseEntityDto>,
    val settings: BackupSettings,
) {
    @Serializable data class BackupEvent(val type: String, val at: Long, val zone: String, val payload: String)
    @Serializable data class BackupDay(val name: String, val weekdays: Int, val exercises: String)
    @Serializable data class BackupRoutine(val name: String, val notes: String, val active: Boolean, val createdAt: Long, val days: List<BackupDay>)
    @Serializable data class ExerciseEntityDto(
        val id: String, val name: String, val equipment: String, val primary: String, val secondary: String,
        val tracking: String, val feeds: String, val description: String, val instructions: String,
    )
    @Serializable data class BackupSettings(val unit: String, val mode: String, val restSeconds: Int? = null)

    companion object {
        const val APP = "lvl"
        const val VERSION = 1
    }
}

/**
 * Moving data in and out: Strong/Hevy import, CSV export, and the JSON backup that holds everything.
 * Files are read and written by the caller (the system file picker), so this never touches storage permissions.
 */
@Singleton
class DataTransfer @Inject constructor(
    private val db: LvlDatabase,
    private val sessions: SessionDao,
    private val routines: RoutineDao,
    private val exerciseDao: ExerciseDao,
    private val exercises: ExerciseRepository,
    private val history: HistoryRepository,
    private val settings: SettingsRepository,
    private val log: EventLog,
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    /**
     * Imports a Strong or Hevy export. Workouts get a stable id from their time and name, so importing the same file
     * twice adds nothing. Imported sets count for records and stats but never flash as new PRs.
     */
    suspend fun import(text: String, assumedUnit: WeightUnit, zone: ZoneId = ZoneId.systemDefault()): ImportReport {
        val parsed = WorkoutImport.parse(text, assumedUnit)
        val library = exercises.all().toMutableList()
        val created = mutableListOf<String>()
        val ids = mutableMapOf<String, String>()
        for (name in parsed.workouts.flatMap { w -> w.sets.map { it.exercise } }.distinct()) {
            val found = ExerciseMatcher.match(name, library)
            ids[name] = found?.id ?: run {
                val cardio = parsed.workouts.flatMap { it.sets }.filter { it.exercise == name }.all { it.weightKg == null && it.reps == null }
                val custom = Exercise(
                    id = "", name = name, equipment = ExerciseMatcher.equipmentOf(name), primary = emptyList(), secondary = emptyList(),
                    tracking = if (cardio) Tracking.CARDIO else Tracking.WEIGHT_REPS,
                    feeds = if (cardio) StatFeed.STAMINA else StatFeed.STRENGTH, custom = true,
                )
                exercises.saveCustom(custom).also { library += custom.copy(id = it); created += name }
            }
        }
        var added = 0
        var already = 0
        db.withTransaction {
            for (w in parsed.workouts) {
                val id = "import:" + UUID.nameUUIDFromBytes("${parsed.source}|${w.start}|${w.name}".toByteArray())
                if (sessions.workout(id) != null) { already++; continue }
                val start = w.start.atZone(zone).toInstant().toEpochMilli()
                log.record(Event.WorkoutStarted(id, null, null, w.name, WorkoutSource.IMPORT.name, start))
                val slots = w.sets.map { it.exercise }.distinct()
                val positions = mutableMapOf<String, Int>()
                w.sets.forEach { s ->
                    val pos = positions.merge(s.exercise, 1, Int::plus)!! - 1
                    log.record(
                        Event.SetLogged(
                            workoutId = id, setId = UUID.randomUUID().toString(), slot = slots.indexOf(s.exercise), position = pos,
                            exerciseId = ids.getValue(s.exercise), type = s.type.name, reps = s.reps, weightKg = s.weightKg,
                            seconds = s.seconds, meters = s.meters, isPr = false, doneAt = start,
                        ),
                    )
                }
                log.record(Event.WorkoutFinished(id, start + (w.minutes ?: 0) * 60_000L))
                added++
            }
        }
        return ImportReport(parsed.source, added, already, parsed.skippedRows, created)
    }

    /** One row per done set, in kilograms, readable by any spreadsheet. */
    suspend fun exportCsv(): String {
        val names = exercises.all().associate { it.id to it.name }
        val out = StringBuilder()
        out.appendLine(Csv.line(listOf("date", "workout", "source", "exercise", "set_type", "set_number", "weight_kg", "reps", "seconds", "meters", "pr")))
        history.observeWorkouts().first().sortedBy { it.workout.startedAt }.forEach { w ->
            val at = Instant.ofEpochMilli(w.workout.startedAt).atZone(ZoneId.of(w.workout.zone)).toLocalDateTime()
            w.sets.forEach { s ->
                out.appendLine(
                    Csv.line(
                        listOf(at, w.workout.name, w.workout.source.name.lowercase(), names[s.exerciseId] ?: s.exerciseId, s.type.name.lowercase(),
                            s.position + 1, s.weightKg, s.reps, s.seconds, s.meters, if (s.isPr) "yes" else ""),
                    ),
                )
            }
        }
        return out.toString()
    }

    /** Everything needed to rebuild the app on another phone: the event log, routines, custom exercises, settings. */
    suspend fun backup(now: Long = System.currentTimeMillis()): String {
        val s = settings.current()
        val days = routines.allDays().groupBy { it.routineId }
        val backup = Backup(
            app = Backup.APP, version = Backup.VERSION, exportedAt = now,
            events = sessions.events().map { Backup.BackupEvent(it.type, it.at, it.zone, it.payload) },
            routines = routines.allRoutines().map { r ->
                Backup.BackupRoutine(r.name, r.notes, r.active, r.createdAt, days[r.id].orEmpty().map { Backup.BackupDay(it.name, it.weekdays, it.exercises) })
            },
            customExercises = exerciseDao.customs().map {
                Backup.ExerciseEntityDto(it.id, it.name, it.equipment, it.primary, it.secondary, it.tracking, it.feeds, it.description, it.instructions)
            },
            settings = Backup.BackupSettings(s.unit.name, s.mode.name, s.restSeconds),
        )
        return json.encodeToString(Backup.serializer(), backup)
    }

    /**
     * Replaces everything with a backup. The file is fully parsed and checked before anything is touched,
     * and the replacement is one transaction: a bad file changes nothing.
     */
    suspend fun restore(text: String) {
        val b = runCatching { json.decodeFromString(Backup.serializer(), text) }.getOrNull()
        require(b != null && b.app == Backup.APP) { "This isn't an lvl backup." }
        require(b.version <= Backup.VERSION) { "This backup comes from a newer version of lvl. Update the app first." }
        db.withTransaction {
            sessions.clearEvents()
            routines.deleteAll()
            exerciseDao.deleteCustom()
            sessions.insertEvents(b.events.map { EventEntity(type = it.type, at = it.at, zone = it.zone, payload = it.payload) })
            exerciseDao.upsert(b.customExercises.map { ExerciseEntity(it.id, it.name, it.equipment, it.primary, it.secondary, it.tracking, it.feeds, it.description, it.instructions, true) })
            b.routines.forEach { r ->
                val id = routines.insert(RoutineEntity(name = r.name, notes = r.notes, active = r.active, createdAt = r.createdAt))
                routines.insertDayEntities(r.days.mapIndexed { i, d -> RoutineDayEntity(routineId = id, position = i, name = d.name, weekdays = d.weekdays, exercises = d.exercises) })
            }
            log.rebuild()
        }
        WeightUnit.entries.firstOrNull { it.name == b.settings.unit }?.let { settings.setUnit(it) }
        AthleteMode.entries.firstOrNull { it.name == b.settings.mode }?.let { settings.setMode(it) }
        settings.setRestSeconds(b.settings.restSeconds)
    }

    /**
     * Deletes everything the user made: the event log (so workouts, body metrics and quests), routines, custom
     * exercises, synced activity and settings. The built-in exercise catalogue stays. Afterwards the app is a fresh
     * install and onboarding shows again. One transaction for the database, so a failure leaves the data whole.
     */
    suspend fun deleteEverything() {
        db.withTransaction {
            sessions.clearEvents()
            routines.deleteAll()
            exerciseDao.deleteCustom()
            log.rebuild()
        }
        settings.reset()
    }
}
