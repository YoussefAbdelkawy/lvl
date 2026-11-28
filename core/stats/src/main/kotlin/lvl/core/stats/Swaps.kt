package lvl.core.stats

import lvl.core.model.Equipment
import lvl.core.model.Exercise
import kotlin.math.round

/**
 * "Machine busy": three exercises that hit the same muscle. Ordering follows openGym's backup-suggestions.js:
 * other equipment first (the same kit is probably what's taken), then the closest muscle overlap.
 */
object Swaps {
    fun alternatives(current: Exercise, library: List<Exercise>, n: Int = 3): List<Exercise> {
        val main = current.primary.toSet()
        if (main.isEmpty()) return emptyList()
        val support = current.secondary.toSet()
        return library.asSequence()
            .filter { it.id != current.id && it.tracking == current.tracking && it.primary.any { m -> m in main } }
            .sortedWith(
                compareBy<Exercise> { it.equipment == current.equipment }
                    .thenByDescending { it.primary.count { m -> m in main } * 2 + it.secondary.count { m -> m in support } }
                    .thenBy { it.name.length },
            )
            .take(n)
            .toList()
    }

    /**
     * How heavy each kind of equipment feels for the same muscle, relative to a barbell. Dumbbell loads are
     * per hand. Rough by nature; the converted number is only a starting point, and the user's own history
     * for the new exercise always wins.
     */
    private val factor = mapOf(
        Equipment.BARBELL to 1.0, Equipment.EZ_BAR to 0.9, Equipment.TRAP_BAR to 1.05, Equipment.SMITH to 0.9,
        Equipment.MACHINE to 1.1, Equipment.CABLE to 0.7, Equipment.DUMBBELL to 0.4, Equipment.KETTLEBELL to 0.4,
    )

    /** Converts [weightKg] on [from] to [to], rounded to [stepKg]. Null when either side takes no load. */
    fun convert(weightKg: Double, from: Equipment, to: Equipment, stepKg: Double): Double? {
        val a = factor[from] ?: return null
        val b = factor[to] ?: return null
        return round(weightKg * b / a / stepKg) * stepKg
    }
}
