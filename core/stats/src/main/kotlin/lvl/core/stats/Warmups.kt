package lvl.core.stats

import kotlin.math.floor

/** One warm-up set: weight in kg, reps. */
data class WarmupSet(val weightKg: Double, val reps: Int)

/**
 * One-tap warm-up generator. The ramp is openGym's warmup-ramp.js table ("the way a coach would write it"):
 *
 *   compound, 60 kg+     bar × 10, 40% × 5, 60% × 3, 80% × 1
 *   compound, 30–60 kg   bar × 10, 70% × 3
 *   compound, < 30 kg    bar × 10
 *   isolation, 40 kg+    50% × 10, 75% × 4
 *   isolation, 10–40 kg  50% × 10
 *   isolation, < 10 kg   nothing
 *
 * Without a bar the bar rung becomes 40–50% of the work weight. Every rung is rounded down to [stepKg],
 * never below the bar and never as heavy as the work set; duplicates collapse.
 */
object Warmups {
    fun generate(workKg: Double, compound: Boolean, barKg: Double?, stepKg: Double): List<WarmupSet> {
        if (workKg <= 0) return emptyList()
        val rungs: List<Pair<Double?, Int>> = when {
            compound && workKg >= 60 -> listOf(null to 10, 0.4 to 5, 0.6 to 3, 0.8 to 1)
            compound && workKg >= 30 -> listOf(null to 10, 0.7 to 3)
            compound -> listOf(null to 10)
            workKg >= 40 -> listOf(0.5 to 10, 0.75 to 4)
            workKg >= 10 -> listOf(0.5 to 10)
            else -> emptyList()
        }
        val floorKg = barKg ?: 0.0
        return rungs.mapNotNull { (pct, reps) ->
            val raw = when {
                pct != null -> workKg * pct
                barKg != null -> barKg
                else -> workKg * 0.45
            }
            val w = maxOf(floorKg, floor(raw / stepKg) * stepKg)
            if (w >= workKg) null else WarmupSet(w, reps)
        }.distinctBy { it.weightKg }
    }

    private val COMPOUND = Regex("squat|deadlift|\\bpress\\b|\\brow\\b|pull-?up|chin-?up|\\bdips?\\b|lunge|clean|snatch|jerk|thrust|good ?morning|step-?up|push-?up|leg press|hack|rack pull|pulldown|swing", RegexOption.IGNORE_CASE)
    private val ISOLATION = Regex("curl|extension|raise|\\bfly\\b|kickback|shrug|calf|crunch|pullover|pushdown|face pull|wrist|adduct|abduct|lateral|stretch|twist", RegexOption.IGNORE_CASE)

    /** Read off the name like openGym does: isolation words win ("leg extension" is no squat). */
    fun isCompound(name: String) = COMPOUND.containsMatchIn(name) && !ISOLATION.containsMatchIn(name)
}
