package lvl.core.data

import java.time.DayOfWeek
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import lvl.core.data.db.ExerciseEntity
import lvl.core.data.db.RoutineDayEntity
import lvl.core.data.db.RoutineEntity
import lvl.core.model.Equipment
import lvl.core.model.Exercise
import lvl.core.model.Muscle
import lvl.core.model.PlannedExercise
import lvl.core.model.Routine
import lvl.core.model.RoutineDay
import lvl.core.model.StatFeed
import lvl.core.model.Tracking

internal val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
private val steps = ListSerializer(String.serializer())
private val planned = ListSerializer(PlannedExercise.serializer())

private fun muscles(csv: String) = csv.split(',').filter { it.isNotBlank() }.mapNotNull { name ->
    Muscle.entries.firstOrNull { it.name == name }
}

internal fun ExerciseEntity.toModel() = Exercise(
    id = id,
    name = name,
    equipment = Equipment.valueOf(equipment),
    primary = muscles(primary),
    secondary = muscles(secondary),
    tracking = Tracking.valueOf(tracking),
    feeds = StatFeed.valueOf(feeds),
    description = description,
    instructions = json.decodeFromString(steps, instructions),
    custom = custom,
)

internal fun Exercise.toEntity() = ExerciseEntity(
    id = id,
    name = name,
    equipment = equipment.name,
    primary = primary.joinToString(",") { it.name },
    secondary = secondary.joinToString(",") { it.name },
    tracking = tracking.name,
    feeds = feeds.name,
    description = description,
    instructions = json.encodeToString(steps, instructions),
    custom = custom,
)

internal fun weekdayBits(days: Set<DayOfWeek>) = days.fold(0) { acc, d -> acc or (1 shl (d.value - 1)) }
internal fun weekdaysOf(bits: Int) = DayOfWeek.entries.filter { bits and (1 shl (it.value - 1)) != 0 }.toSet()

internal fun RoutineDayEntity.toModel() = RoutineDay(id, name, json.decodeFromString(planned, exercises), weekdaysOf(weekdays))

internal fun RoutineDay.toEntity() = RoutineDayEntity(
    id = id, routineId = 0, position = 0, name = name, weekdays = weekdayBits(weekdays),
    exercises = json.encodeToString(planned, exercises),
)

internal fun RoutineEntity.toModel(days: List<RoutineDayEntity>) =
    Routine(id, name, notes, days.sortedBy { it.position }.map { it.toModel() }, active)
