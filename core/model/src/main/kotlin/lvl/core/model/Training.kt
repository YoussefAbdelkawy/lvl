package lvl.core.model

import java.time.DayOfWeek
import kotlinx.serialization.Serializable

enum class SetType(val label: String, val short: String) {
    WARMUP("Warm-up", "W"), WORKING("Working", ""), DROP("Drop set", "D"), FAILURE("To failure", "F"),
}

enum class WeightUnit(val label: String) {
    KG("kg"), LB("lb");

    fun fromKg(kg: Double): Double = if (this == KG) kg else kg / KG_PER_LB
    fun toKg(value: Double): Double = if (this == KG) value else value * KG_PER_LB

    companion object {
        const val KG_PER_LB = 0.45359237
    }
}

/** Chosen in onboarding. Changes defaults and suggestions, never what the user may do. */
enum class AthleteMode(val label: String, val blurb: String) {
    LIFTER("Lifter", "Muscle and strength, balanced splits"),
    POWERLIFTER("Powerlifter", "Squat, bench, deadlift and heavy singles"),
    RUNNER("Runner", "Miles first, strength to support them"),
    CROSSFIT("CrossFit", "Mixed workouts, lifts and conditioning"),
    HYBRID("Hybrid", "Lifting and endurance in equal parts"),
}

/** A set in a plan. Weights are always stored in kilograms; the UI converts. */
@Serializable
data class PlannedSet(
    val type: SetType = SetType.WORKING,
    val reps: Int? = null,
    val weightKg: Double? = null,
    val seconds: Int? = null,
    val meters: Int? = null,
)

@Serializable
data class PlannedExercise(
    val exerciseId: String,
    val sets: List<PlannedSet>,
    /** Exercises sharing a non-null group in the same day form a superset. */
    val supersetGroup: Int? = null,
    val restSeconds: Int = 90,
    val notes: String = "",
)

data class RoutineDay(
    val id: Long = 0,
    val name: String,
    val exercises: List<PlannedExercise>,
    /** Weekdays this day is pinned to. Empty means "next in rotation". */
    val weekdays: Set<DayOfWeek> = emptySet(),
)

data class Routine(
    val id: Long = 0,
    val name: String,
    val notes: String = "",
    val days: List<RoutineDay>,
    val active: Boolean = false,
)
