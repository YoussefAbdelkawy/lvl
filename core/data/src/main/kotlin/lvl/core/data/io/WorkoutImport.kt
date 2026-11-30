package lvl.core.data.io

import java.text.Normalizer
import java.time.LocalDateTime
import lvl.core.model.SetType
import lvl.core.model.WeightUnit

data class ImportedSet(
    val exercise: String,
    val type: SetType,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val seconds: Int? = null,
    val meters: Int? = null,
)

data class ImportedWorkout(val name: String, val start: LocalDateTime, val minutes: Int?, val sets: List<ImportedSet>)

data class ParsedImport(val source: String, val workouts: List<ImportedWorkout>, val skippedRows: Int)

/**
 * Reads workout exports from Strong and Hevy. Column positions vary between app versions, so columns are found by
 * header name. Formats and their quirks follow openGym's importer (import-csv.js) and its sample rows:
 *
 *   Strong (older)  Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,Notes,Workout Notes,RPE
 *   Strong (newer)  "Workout #";"Date";"Workout Name";"Duration (sec)";"Exercise Name";"Set Order";"Weight (kg)";"Reps";…
 *   Hevy            title,start_time,end_time,description,exercise_title,superset_id,exercise_notes,set_index,set_type,
 *                   weight_kg|weight_lbs,reps,distance_km|distance_miles,duration_seconds,rpe
 */
object WorkoutImport {
    private const val MAX_KG = 2000.0
    private const val MAX_REPS = 1000

    fun parse(text: String, assumedUnit: WeightUnit): ParsedImport {
        val rows = Csv.parse(text)
        require(rows.isNotEmpty()) { "The file is empty." }
        val header = rows.first().map(::norm)
        fun col(vararg names: String) = names.firstNotNullOfOrNull { n -> header.indexOf(n).takeIf { it >= 0 } }
        val isHevy = "exercise title" in header && "start time" in header
        val isStrong = "exercise name" in header && "set order" in header
        require(isHevy || isStrong) { "This doesn't look like a Strong or Hevy export." }

        val cDate = if (isHevy) col("start time") else col("date")
        val cEnd = col("end time")
        val cName = col("title", "workout name")
        val cExercise = col("exercise title", "exercise name")
        val cOrder = col("set order")
        val cType = col("set type")
        val cWeightKg = col("weight kg")
        val cWeightLb = col("weight lbs", "weight lb")
        val cWeight = col("weight")
        val cReps = col("reps")
        val cKm = col("distance km")
        val cMiles = col("distance miles")
        val cMeters = col("distance meters")
        val cDistance = col("distance")
        val cSeconds = col("duration seconds", "seconds")
        val cDurationSec = col("duration sec")
        val cDuration = col("duration")

        var skipped = 0
        data class Row(val name: String, val start: LocalDateTime, val minutes: Int?, val set: ImportedSet)
        val parsed = rows.drop(1).mapNotNull { r ->
            fun at(i: Int?) = i?.let { r.getOrNull(it)?.trim() }.orEmpty()
            val start = parseWhen(at(cDate))
            val exercise = at(cExercise)
            if (start == null || exercise.isBlank()) { skipped++; return@mapNotNull null }
            val type = if (isHevy) when (at(cType).lowercase()) {
                "warmup" -> SetType.WARMUP
                "dropset" -> SetType.DROP
                "failure" -> SetType.FAILURE
                else -> SetType.WORKING
            } else when (at(cOrder).uppercase()) {
                "W" -> SetType.WARMUP
                "D" -> SetType.DROP
                "F" -> SetType.FAILURE
                "REST TIMER", "NOTE" -> return@mapNotNull null // not sets
                else -> SetType.WORKING
            }
            val weightKg = num(at(cWeightKg))
                ?: num(at(cWeightLb))?.let(WeightUnit.LB::toKg)
                ?: num(at(cWeight))?.let(assumedUnit::toKg)
            val meters = num(at(cMeters))
                ?: num(at(cKm))?.times(1000)
                ?: num(at(cMiles))?.times(1609.344)
                ?: num(at(cDistance))?.let { if (assumedUnit == WeightUnit.LB) it * 1609.344 else it * 1000 }
            val reps = num(at(cReps))?.toInt()
            val seconds = num(at(cSeconds))?.toInt()
            val set = ImportedSet(
                exercise = exercise,
                type = type,
                weightKg = weightKg?.takeIf { it > 0 && it < MAX_KG },
                reps = reps?.takeIf { it in 1..MAX_REPS },
                seconds = seconds?.takeIf { it > 0 },
                meters = meters?.takeIf { it > 0 }?.toInt(),
            )
            if (set.weightKg == null && set.reps == null && set.seconds == null && set.meters == null) { skipped++; return@mapNotNull null }
            val minutes = when {
                cEnd != null -> parseWhen(at(cEnd))?.let { java.time.Duration.between(start, it).toMinutes().toInt() }
                cDurationSec != null -> num(at(cDurationSec))?.let { (it / 60).toInt() }
                else -> strongDuration(at(cDuration))
            }
            Row(at(cName).ifBlank { "Workout" }, start, minutes?.takeIf { it > 0 }, set)
        }
        val workouts = parsed.groupBy { it.start to it.name }.map { (key, rows) ->
            ImportedWorkout(key.second, key.first, rows.first().minutes, rows.map { it.set })
        }.sortedBy { it.start }
        return ParsedImport(if (isHevy) "Hevy" else "Strong", workouts, skipped)
    }

    /** "2h 38m", "52m", "1h". */
    private fun strongDuration(s: String): Int? {
        val h = Regex("(\\d+)\\s*h").find(s)?.groupValues?.get(1)?.toInt() ?: 0
        val m = Regex("(\\d+)\\s*m").find(s)?.groupValues?.get(1)?.toInt() ?: 0
        return (h * 60 + m).takeIf { it > 0 }
    }

    private fun num(s: String): Double? = s.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

    /** Lowercase, no accents, no punctuation: "Weight (kg)" → "weight kg", "start_time" → "start time". */
    internal fun norm(s: String) = strip(s).lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun strip(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    // Month words as Strong and Hevy localise them (from openGym's import-csv.js MON table).
    private val MONTHS = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6, "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
        "janv" to 1, "fevr" to 2, "mars" to 3, "avri" to 4, "avr" to 4, "mai" to 5, "juin" to 6, "juil" to 7, "aout" to 8, "sept" to 9, "octo" to 10, "nove" to 11, "dece" to 12,
        "ene" to 1, "fev" to 2, "abr" to 4, "ago" to 8, "set" to 9, "out" to 10, "dic" to 12,
        "mrz" to 3, "mei" to 5, "okt" to 10, "dez" to 12, "maart" to 3, "mrt" to 3,
        "gen" to 1, "mag" to 5, "giu" to 6, "lug" to 7, "ott" to 10,
    )

    private fun month(word: String): Int? {
        val k = strip(word).lowercase()
        return MONTHS[k] ?: MONTHS[k.take(4)] ?: MONTHS[k.take(3)]
    }

    /** "2026-04-02 18:05:00", "2026-04-02T18:05", "03 Mar 2025, 18:00", "3 févr. 2026, 18:00", "Mar 3, 2025 18:00". */
    fun parseWhen(s: String): LocalDateTime? {
        val v = s.trim()
        Regex("^(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})(?:[T ](\\d{1,2}):(\\d{2}))?").find(v)?.let { m ->
            return day(m.groupValues[1], m.groupValues[2].toInt(), m.groupValues[3], m.groupValues[4], m.groupValues[5])
        }
        Regex("^(\\d{1,2})\\s+(\\p{L}{3,})\\.?\\s+(\\d{4})(?:,?\\s+(\\d{1,2}):(\\d{2}))?").find(v)?.let { m ->
            month(m.groupValues[2])?.let { return day(m.groupValues[3], it, m.groupValues[1], m.groupValues[4], m.groupValues[5]) }
        }
        Regex("^(\\p{L}{3,})\\.?\\s+(\\d{1,2}),?\\s+(\\d{4})(?:,?\\s+(\\d{1,2}):(\\d{2}))?").find(v)?.let { m ->
            month(m.groupValues[1])?.let { return day(m.groupValues[3], it, m.groupValues[2], m.groupValues[4], m.groupValues[5]) }
        }
        return null
    }

    private fun day(y: String, mo: Int, d: String, h: String, mi: String): LocalDateTime? = runCatching {
        LocalDateTime.of(y.toInt(), mo, d.toInt(), h.toIntOrNull() ?: 12, mi.toIntOrNull() ?: 0)
    }.getOrNull()?.takeIf { it.year >= 1900 }
}
