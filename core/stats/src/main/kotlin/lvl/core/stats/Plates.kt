package lvl.core.stats

import lvl.core.model.WeightUnit

/** Plates per side for a barbell load, ported from openGym's plates.js standard sets. */
object Plates {
    val STANDARD = mapOf(
        WeightUnit.KG to listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25),
        WeightUnit.LB to listOf(45.0, 35.0, 25.0, 10.0, 5.0, 2.5),
    )
    val BAR = mapOf(WeightUnit.KG to 20.0, WeightUnit.LB to 45.0)

    data class Loading(val perSide: List<Double>, val remainder: Double)

    /**
     * [total] and [bar] are in [unit]. Greedy is exact for these standard denominations with unlimited pairs.
     * shortcut: no per-gym plate inventory; upgrade to openGym's dynamic-programming stack if users ask for one.
     */
    fun perSide(total: Double, unit: WeightUnit, bar: Double = BAR.getValue(unit)): Loading {
        var left = (total - bar) / 2
        if (left <= 0) return Loading(emptyList(), 0.0)
        val out = mutableListOf<Double>()
        for (p in STANDARD.getValue(unit)) {
            while (left + 1e-9 >= p) { out += p; left -= p }
        }
        return Loading(out, if (left < 1e-6) 0.0 else left * 2)
    }

    /** The smallest jump a barbell can make: two of the smallest plates. */
    fun step(unit: WeightUnit) = STANDARD.getValue(unit).last() * 2
}
