package lvl.core.data.io

import lvl.core.model.Equipment
import lvl.core.model.Exercise

/**
 * Finds the catalogue exercise an imported name means. Strong and Hevy write "Bench Press (Barbell)";
 * the catalogue says "Barbell Bench Press". Order, like openGym's exerciseCandidates: a known alias, then an exact
 * name, then the shortest name that contains every word. No guessing beyond that: unknown names become custom exercises.
 */
object ExerciseMatcher {
    /** Common Strong / Hevy names whose words don't line up with the catalogue's. */
    private val ALIASES = mapOf(
        "squat barbell" to "og:0043", "deadlift barbell" to "og:0032", "overhead press barbell" to "og:1162",
        "pull up" to "og:0652", "chin up" to "og:1326", "lat pulldown cable" to "og:0150", "seated row cable" to "og:0861",
        "triceps pushdown" to "og:0201", "triceps pushdown cable" to "og:0201", "running treadmill" to "lvl:running",
        "running" to "lvl:running", "plank" to "og:0463", "leg press" to "og:2224", "leg press machine" to "og:2224",
        "bicep curl barbell" to "og:0031", "bent over row barbell" to "og:0027", "romanian deadlift barbell" to "og:0085",
        "hip thrust barbell" to "og:1060", "lateral raise dumbbell" to "og:0334", "leg extension machine" to "og:0585",
        "lying leg curl machine" to "og:0586", "incline bench press dumbbell" to "og:0314", "bench press dumbbell" to "og:0289",
        "hammer curl dumbbell" to "og:0313", "face pull cable" to "og:5609", "face pull" to "og:5609", "front squat barbell" to "og:0042",
        "cycling" to "lvl:cycling", "cycling indoor" to "lvl:cycling", "rowing machine" to "lvl:rowing-machine",
        "push up" to "og:0662", "walking" to "lvl:walking", "elliptical trainer" to "lvl:elliptical",
    )

    private fun words(s: String) = WorkoutImport.norm(s).split(' ').filter { it.isNotBlank() }

    fun match(name: String, library: List<Exercise>): Exercise? {
        val byId = library.associateBy { it.id }
        val key = WorkoutImport.norm(name)
        ALIASES[key]?.let { byId[it] }?.let { return it }
        // "Bench Press (Barbell)" → "barbell bench press"
        val m = Regex("^(.*?)\\s*\\(([^)]*)\\)\\s*$").find(name.trim())
        val flipped = if (m != null) WorkoutImport.norm(m.groupValues[2] + " " + m.groupValues[1]) else key
        library.firstOrNull { WorkoutImport.norm(it.name) == flipped || WorkoutImport.norm(it.name) == key }?.let { return it }
        val want = words(flipped).map { it.removeSuffix("s") }
        if (want.isEmpty()) return null
        return library
            .filter { e -> val have = words(e.name).map { it.removeSuffix("s") }; want.all { it in have } }
            .minByOrNull { it.name.length }
    }

    /** Equipment named in brackets, for a custom exercise made from an unknown name. */
    fun equipmentOf(name: String): Equipment {
        val n = WorkoutImport.norm(name)
        return when {
            "dumbbell" in n -> Equipment.DUMBBELL
            "barbell" in n -> Equipment.BARBELL
            "cable" in n -> Equipment.CABLE
            "machine" in n -> Equipment.MACHINE
            "smith" in n -> Equipment.SMITH
            "kettlebell" in n -> Equipment.KETTLEBELL
            "band" in n -> Equipment.BAND
            else -> Equipment.OTHER
        }
    }
}
