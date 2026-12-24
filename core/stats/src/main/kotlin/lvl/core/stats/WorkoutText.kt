package lvl.core.stats

import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import lvl.core.model.Exercise
import lvl.core.model.PlannedExercise
import lvl.core.model.PlannedSet
import lvl.core.model.Tracking
import lvl.core.model.WeightUnit

/** What was said about one exercise's sets. Null means it wasn't said, and the usual default applies. */
@Serializable
data class Prescription(
    val sets: Int? = null,
    /** One number for every set, or one per set ("12, 10, 8"). */
    val reps: List<Int> = emptyList(),
    /** The top of a rep range ("8 to 12"). The plan starts at the bottom and keeps the range as a note. */
    val repsMax: Int? = null,
    val seconds: Int? = null,
    val meters: Int? = null,
    val weightKg: Double? = null,
    val restSeconds: Int? = null,
) {
    internal val hasAmount get() = reps.isNotEmpty() || seconds != null || meters != null
    internal val isEmpty get() = this == Prescription()
    internal val onlyExtras get() = sets == null && !hasAmount

    /** Whether [other] only says things this one leaves open. */
    internal fun accepts(other: Prescription) = (sets == null || other.sets == null) && !(hasAmount && other.hasAmount) &&
        (weightKg == null || other.weightKg == null) && (restSeconds == null || other.restSeconds == null)

    /** This prescription with its gaps filled from [other]. */
    internal fun or(other: Prescription) = Prescription(
        sets = sets ?: other.sets,
        reps = if (hasAmount) reps else other.reps,
        repsMax = if (hasAmount) repsMax else other.repsMax,
        seconds = if (hasAmount) seconds else other.seconds,
        meters = if (hasAmount) meters else other.meters,
        weightKg = weightKg ?: other.weightKg,
        restSeconds = restSeconds ?: other.restSeconds,
    )

    /** The number that counts for [tracking] in its own unit: reps, seconds, minutes (cardio) or metres. */
    fun amount(tracking: Tracking): Int = when (tracking) {
        Tracking.WEIGHT_REPS, Tracking.REPS -> reps.firstOrNull() ?: 10
        // "Plank 3x60" and "run 20" name seconds and minutes without saying so.
        Tracking.TIME -> seconds ?: reps.firstOrNull() ?: 45
        Tracking.CARDIO -> seconds?.let { (it / 60.0).roundToInt().coerceAtLeast(1) } ?: reps.firstOrNull() ?: 20
        Tracking.DISTANCE -> meters ?: reps.firstOrNull() ?: 40
    }

    fun withAmount(tracking: Tracking, value: Int): Prescription {
        val clean = copy(reps = emptyList(), repsMax = null, seconds = null, meters = null)
        return when (tracking) {
            Tracking.WEIGHT_REPS, Tracking.REPS -> clean.copy(reps = listOf(value))
            Tracking.TIME -> clean.copy(seconds = value)
            Tracking.CARDIO -> clean.copy(seconds = value * 60)
            Tracking.DISTANCE -> clean.copy(meters = value)
        }
    }

    fun setCount(tracking: Tracking): Int = sets ?: reps.size.takeIf { it > 1 } ?: if (tracking == Tracking.CARDIO) 1 else 3

    /** The planned exercise this describes, with the app's usual defaults for everything that wasn't said. */
    fun toPlan(e: Exercise, defaultRest: Int): PlannedExercise {
        val t = e.tracking
        val n = setCount(t)
        val amount = amount(t)
        val planned = List(n) { i ->
            when (t) {
                Tracking.WEIGHT_REPS -> PlannedSet(reps = reps.getOrNull(i) ?: amount, weightKg = weightKg)
                Tracking.REPS -> PlannedSet(reps = reps.getOrNull(i) ?: amount)
                Tracking.TIME -> PlannedSet(seconds = amount)
                Tracking.CARDIO -> PlannedSet(seconds = amount * 60)
                Tracking.DISTANCE -> PlannedSet(meters = amount)
            }
        }
        // What this kind of exercise can't store as a number is kept in words, not dropped.
        val notes = listOfNotNull(
            repsMax?.takeIf { t == Tracking.WEIGHT_REPS || t == Tracking.REPS }?.let { "${reps.first()}-$it reps" },
            seconds?.takeIf { t != Tracking.TIME && t != Tracking.CARDIO }?.let { "$it s per set" },
            meters?.takeIf { t != Tracking.DISTANCE }?.let { if (it >= 1000) "${it / 100 / 10.0} km".replace(".0 ", " ") else "$it m" },
            weightKg?.takeIf { t != Tracking.WEIGHT_REPS }?.let { "${(it * 10).roundToInt() / 10.0} kg".replace(".0 ", " ") },
        )
        return PlannedExercise(
            exerciseId = e.id,
            sets = planned,
            restSeconds = restSeconds ?: if (t == Tracking.CARDIO) 0 else defaultRest,
            notes = notes.joinToString(", "),
        )
    }
}

/** One exercise found in a description. */
@Serializable
data class DescribedExercise(
    /** The user's own words, shown on the card so a wrong match is easy to spot. */
    val said: String,
    /** Null when nothing in the library fits: the user picks one, and the sets they said are kept. */
    val exerciseId: String?,
    /** False when this is only the closest match. */
    val sure: Boolean,
    /** Other exercises these words could mean, best first. */
    val alternatives: List<String> = emptyList(),
    val sets: Prescription = Prescription(),
)

data class WorkoutDescription(
    val exercises: List<DescribedExercise>,
    /** Parts that didn't look like an exercise, in the user's words. Shown, so nothing vanishes silently. */
    val ignored: List<String>,
)

/**
 * Turns "bench press 4 sets of 8, then squats and leg press 3 sets each" into exercises and sets. It runs on the
 * phone with plain rules: no server, no cost, works offline, and the same words always give the same plan.
 * Dictated text has no commas, so it never relies on them.
 */
object WorkoutText {
    private const val MAX_SETS = 20

    /** Gym words a speech model may not expect. Told to listen for them, it hears "lat pulldowns", not "lap pull downs". */
    val SPOKEN_TERMS: List<String> = listOf(
        "bench press", "incline dumbbell press", "overhead press", "shoulder press", "squats", "goblet squats", "hack squat",
        "Bulgarian split squats", "deadlift", "Romanian deadlift", "RDLs", "leg press", "leg extensions", "leg curls", "hip thrusts",
        "lunges", "calf raises", "lat pulldowns", "pull-ups", "chin-ups", "barbell rows", "cable rows", "face pulls", "shrugs",
        "lateral raises", "rear delt flyes", "chest flyes", "pec deck", "dips", "push-ups", "bicep curls", "hammer curls",
        "preacher curls", "tricep pushdowns", "skull crushers", "plank", "crunches", "hanging leg raises", "kettlebell swings",
        "farmer's walk", "treadmill", "sets", "reps",
    )

    private val FILLER = (
        "i i'm im ive id we you want wanna need would like love will gonna going go to do doing the a an my some it its is be of on for in at so " +
            "um uh erm okay ok please also just maybe finally first firstly second secondly third last lastly start starting begin finish end " +
            "ending warm warmup cool cooldown exercise exercises workout workouts work out routine plan session gym today tomorrow day days " +
            "monday tuesday wednesday thursday friday saturday sunday morning evening add make give me let lets let's have get got that this " +
            "those these there here are with using use by as about around like heavy light lightly slow slowly hard easy good really very " +
            "set sets rep reps repetition repetitions time round rounds superset supersets supersetted warm-up failure until till between " +
            "after before into another more plus time times x per each every all everything both same amount number any kind variation movement " +
            "should could can include including create build put up down new one or side sides hand hands way them they rest resting"
        ).split(' ').toSet()

    private val SEPARATORS = setOf("and", "then", "plus", "next", "followed", "afterwards", "also", "finally", "after", "superset", "supersetted")
    private val EACH = setOf("each", "every", "all", "everything", "both", "per", "apiece")
    private val SIDES = setOf("side", "arm", "leg", "hand", "way", "set", "direction", "foot")
    private val LINKS = setOf("of", "for", "on")
    private val BY = setOf("x", "by", "times", "time", "*", "×")

    private val NUMBERS = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9,
        "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "sixteen" to 16,
        "seventeen" to 17, "eighteen" to 18, "nineteen" to 19, "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50,
        "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90,
    )

    /** What dictation writes for a number right before "sets" or "reps". */
    private val MISHEARD = mapOf("for" to 4, "to" to 2, "too" to 2, "free" to 3, "tree" to 3, "ate" to 8, "tin" to 10, "couple" to 2, "few" to 3, "a" to 1, "won" to 1)

    private val SECONDS = setOf("second", "sec", "s")
    private val MINUTES = setOf("minute", "min")
    private val HOURS = setOf("hour", "hr", "h")
    private val METERS = setOf("m", "meter", "metre")
    private val KILOMETERS = setOf("k", "km", "kilometer", "kilometre")
    private val MILES = setOf("mile", "mi")
    private val KILOS = setOf("kg", "kilo", "kilogram", "kgs")
    private val POUNDS = setOf("lb", "lbs", "pound")
    private val REPS = setOf("rep", "repetition")

    /** A word, number or mark, with where it sits in the original text. */
    private class Tok(val text: String, val number: Double?, val range: IntRange) {
        /** Singular form; unit and set words are compared in it. */
        val word = if (number == null) ExerciseLexicon.singular(text) else ""
    }

    private sealed interface Item
    private class Sets(val p: Prescription, val each: Boolean, val linksForward: Boolean) : Item
    private data object Break : Item
    private class Found(val range: IntRange, val match: ExerciseLexicon.Match?, val others: List<String>, val sure: Boolean) : Item {
        var p = Prescription()
        var cameFromAfter = false
    }

    fun parse(text: String, library: List<Exercise>, unit: WeightUnit = WeightUnit.KG): WorkoutDescription {
        val index = ExerciseLexicon.Index(library)
        val ignored = mutableListOf<IntRange>()
        val items = items(tokens(text), index, unit, ignored)
        attach(items)
        val found = items.filterIsInstance<Found>()
        inherit(found)
        fun words(r: IntRange) = text.substring(r).trim().replace(Regex("\\s+"), " ")
        return WorkoutDescription(
            found.map { DescribedExercise(words(it.range), it.match?.exercise?.id, it.sure, it.others, it.p) },
            ignored.map(::words),
        )
    }

    // ---- Reading words and numbers ----

    private val TOKEN = Regex("\\d+:\\d\\d|\\d+(?:\\.\\d+|,\\d+(?=\\s*(?:kg|kilo|lb|pound)))?|[\\p{L}]+(?:['’]\\p{L}+)?|[,.;:\\n&+@×*/–-]")

    private fun tokens(text: String): List<Tok> {
        val raw = TOKEN.findAll(text.lowercase()).filter { m ->
            // A hyphen only means something between two numbers ("8-12").
            m.value !in setOf("-", "–") || (text.getOrNull(m.range.first - 1)?.isDigit() == true && text.getOrNull(m.range.last + 1)?.isDigit() == true)
        }.map { Tok(it.value.replace('’', '\''), number(it.value), it.range) }.toList()
        val out = mutableListOf<Tok>()
        for ((i, t) in raw.withIndex()) {
            val prev = out.lastOrNull()
            // "twenty five" → 25
            if (t.number != null && prev?.number != null && t.text in NUMBERS && prev.text in NUMBERS && t.number in 1.0..9.0 && prev.number >= 20 && prev.number % 10 == 0.0) {
                out[out.lastIndex] = Tok("${prev.text} ${t.text}", prev.number + t.number, prev.range.first..t.range.last)
                continue
            }
            val next = raw.getOrNull(i + 1)
            val beforeSets = next?.word == "set" || next?.word in REPS || (t.word == "couple" && next?.word == "of")
            val heard = if (beforeSets && prev?.number == null && prev?.text != "of" && prev?.text !in EACH) MISHEARD[t.text] else null
            out += if (heard != null) Tok(t.text, heard.toDouble(), t.range) else t
        }
        return out
    }

    private fun number(s: String): Double? = when {
        ':' in s && s.length > 1 -> s.split(':').let { it[0].toDouble() * 60 + it[1].toDouble() }
        else -> s.replace(',', '.').toDoubleOrNull() ?: NUMBERS[s]?.toDouble()
    }

    // ---- Sets, reps, weights ----

    private class Read(val p: Prescription, val end: Int)

    /** Reads everything about sets that starts at [start]: "4 sets of 8 to 12 reps at 60 kg". */
    private fun readSets(t: List<Tok>, start: Int, unit: WeightUnit): Read? {
        var p = Prescription()
        var i = start
        while (true) {
            // Small words may join the parts, but only if another part follows.
            var j = i
            if (i > start) while (j < t.size && t[j].text in setOf("with", "for", "of", "a", "the", "an")) j++
            val part = readPart(t, j, unit) ?: break
            if (!p.accepts(part.p)) break
            p = p.or(part.p)
            i = part.end
        }
        return if (p.isEmpty) null else Read(p, i)
    }

    private fun readPart(t: List<Tok>, i: Int, unit: WeightUnit): Read? {
        val tok = t.getOrNull(i) ?: return null
        fun word(k: Int) = t.getOrNull(k)?.word
        fun num(k: Int) = t.getOrNull(k)?.number
        if (tok.word == "rest" || tok.word == "resting") {
            var j = i + 1
            while (word(j) in setOf("of", "for", "period", "time", "is", "about")) j++
            val s = duration(t, j) ?: return null
            return Read(Prescription(restSeconds = s.first), s.second)
        }
        if (tok.text == "at" || tok.text == "@") {
            val n = num(i + 1) ?: return null
            val after = word(i + 2)
            if (after == "set" || after in REPS || after in BY || after in SECONDS || after in MINUTES) return null
            return weight(n, after, unit).let { (kg, named) -> Read(Prescription(weightKg = kg), if (named) i + 3 else i + 2) }
        }
        val n = tok.number ?: return null
        // This number names the exercise, not the sets: "one arm row", "45 degree leg press".
        if (word(i + 1) in setOf("arm", "leg", "handed", "legged", "degree", "armed")) return null

        duration(t, i)?.let { (s, end) ->
            var j = end
            while (word(j) == "of") j++
            if (word(j) == "rest" || word(j) == "break" || word(j) == "resting") return Read(Prescription(restSeconds = s), j + 1)
            return Read(Prescription(seconds = s), end)
        }
        val next = word(i + 1)
        when {
            next in KILOS || next in POUNDS -> return Read(Prescription(weightKg = weight(n, next, unit).first), i + 2)
            next in METERS -> return Read(Prescription(meters = n.roundToInt()), i + 2)
            next in KILOMETERS -> return Read(Prescription(meters = (n * 1000).roundToInt()), i + 2)
            next in MILES -> return Read(Prescription(meters = (n * 1609.34).roundToInt()), i + 2)
            next in REPS -> return Read(Prescription(reps = listOf(n.toReps())), i + 2)
        }
        if (next == "set" || (next == "couple" && word(i + 2) == "set") || (tok.text == "couple" && word(i + 2) == "set")) {
            val afterSet = if (next == "set") i + 2 else i + 3
            var j = afterSet
            while (word(j) in setOf("of", "x", "by", "with", "at") && t[j].text != "@") j++
            val amount = readAmount(t, j, n.toSets(), unit)
            return if (amount != null) Read(amount.p.copy(sets = n.toSets()), amount.end) else Read(Prescription(sets = n.toSets()), afterSet)
        }
        if (t.getOrNull(i + 1)?.text in BY && num(i + 2) != null) {
            val amount = readAmount(t, i + 2, n.toSets(), unit) ?: return null
            // "12x3" is three sets of twelve: nobody plans twelve sets.
            val reps = amount.p.reps.singleOrNull()
            val p = if (n > 10 && reps != null && reps <= 10) Prescription(sets = reps, reps = listOf(n.toReps())) else amount.p.copy(sets = n.toSets())
            // "3x10x60"
            val load = if (t.getOrNull(amount.end)?.text in BY) num(amount.end + 1) else null
            if (load != null) {
                val (kg, named) = weight(load, word(amount.end + 2), unit)
                return Read(p.copy(weightKg = kg), amount.end + if (named) 3 else 2)
            }
            return Read(p, amount.end)
        }
        // A range without "sets": "squats 8-12"
        if (t.getOrNull(i + 1)?.text in setOf("-", "–", "to") && num(i + 2) != null) return readAmount(t, i, 1, unit)
        // "bench 4 8" is how fast talkers say four sets of eight.
        if (num(i + 1) != null && n <= 10 && word(i + 2) != "set" && t.getOrNull(i + 2)?.text !in BY) {
            val amount = readAmount(t, i + 1, n.toSets(), unit)
            if (amount != null) return Read(amount.p.copy(sets = n.toSets()), amount.end)
        }
        // A lone number: a few is sets, many is reps.
        return Read(if (n <= 6) Prescription(sets = n.toSets()) else Prescription(reps = listOf(n.toReps())), i + 1)
    }

    /** What each set holds: reps, a rep range, one number per set, or a time or distance. */
    private fun readAmount(t: List<Tok>, i: Int, sets: Int, unit: WeightUnit): Read? {
        fun word(k: Int) = t.getOrNull(k)?.word
        fun num(k: Int) = t.getOrNull(k)?.number
        val n = num(i) ?: return null
        duration(t, i)?.let { (s, end) -> return if (word(end) == "rest") null else Read(Prescription(seconds = s), end) }
        val next = word(i + 1)
        if (next in METERS) return Read(Prescription(meters = n.roundToInt()), i + 2)
        if (next in KILOMETERS) return Read(Prescription(meters = (n * 1000).roundToInt()), i + 2)
        if (next in KILOS || next in POUNDS || next == "set") return null
        fun skipReps(k: Int) = if (word(k) in REPS) k + 1 else k
        val top = num(i + 2)
        if (t.getOrNull(i + 1)?.text in setOf("-", "–", "to", "or") && top != null && top > n && word(i + 3) != "set") {
            return Read(Prescription(reps = listOf(n.toReps()), repsMax = top.toReps()), skipReps(i + 3))
        }
        // "3 sets of 12, 10, 8": only when there is exactly one number per set.
        val each = mutableListOf(n.toReps())
        var j = i + 1
        while (each.size < sets) {
            var k = j
            while (t.getOrNull(k)?.text in setOf(",", "/", "and", "then")) k++
            each += (num(k) ?: break).toReps()
            j = k + 1
        }
        if (sets > 1 && each.size == sets && word(j) != "set" && t.getOrNull(j)?.text !in BY && word(j) !in KILOS && word(j) !in POUNDS) {
            return Read(Prescription(reps = each), skipReps(j))
        }
        return Read(Prescription(reps = listOf(n.toReps())), skipReps(i + 1))
    }

    /** Seconds and the index after them: "90 seconds", "2 minutes 30", "1:30". */
    private fun duration(t: List<Tok>, i: Int): Pair<Int, Int>? {
        val tok = t.getOrNull(i) ?: return null
        val n = tok.number ?: return null
        val u = t.getOrNull(i + 1)?.word
        if (':' in tok.text) return n.roundToInt() to if (u in MINUTES || u in SECONDS) i + 2 else i + 1
        return when (u) {
            in SECONDS -> n.roundToInt() to i + 2
            in HOURS -> (n * 3600).roundToInt() to i + 2
            in MINUTES -> {
                val more = t.getOrNull(i + 2)?.number
                if (more != null && t.getOrNull(i + 3)?.word in SECONDS) (n * 60 + more).roundToInt() to i + 4 else (n * 60).roundToInt() to i + 2
            }
            else -> null
        }
    }

    private fun weight(n: Double, unitWord: String?, unit: WeightUnit): Pair<Double, Boolean> = when (unitWord) {
        in KILOS -> n to true
        in POUNDS -> WeightUnit.LB.toKg(n) to true
        else -> unit.toKg(n) to false
    }

    private fun Double.toSets() = roundToInt().coerceIn(1, MAX_SETS)
    private fun Double.toReps() = roundToInt().coerceIn(1, 999)

    // ---- Finding the exercises ----

    private fun items(t: List<Tok>, index: ExerciseLexicon.Index, unit: WeightUnit, ignored: MutableList<IntRange>): List<Item> {
        val out = mutableListOf<Item>()
        val run = mutableListOf<Tok>()
        fun flush(nextToSets: Boolean) {
            if (run.isNotEmpty()) out += exercises(run, index, nextToSets || out.lastOrNull() is Sets, ignored)
            run.clear()
        }
        fun isEach(k: Int) = t.getOrNull(k)?.text in EACH && t.getOrNull(k + 1)?.word !in SIDES
        var i = 0
        while (i < t.size) {
            val tok = t[i]
            // "each side", "per arm": says how, not how many.
            if (tok.text in EACH && t.getOrNull(i + 1)?.word in SIDES) { i += 2; continue }
            val read = readSets(t, i, unit)
            if (read != null) {
                flush(nextToSets = true)
                var end = read.end
                var each = false
                for (k in maxOf(0, i - 3) until i) if (isEach(k) && (k + 1 until i).all { t[it].number == null && t[it].text in FILLER }) each = true
                if (isEach(end)) {
                    each = true
                    end++
                } else if (t.getOrNull(end)?.text in LINKS && isEach(end + 1)) {
                    // "3 sets of each", "for all of them"
                    each = true
                    end += 2
                }
                out += Sets(read.p, each, linksForward = t.getOrNull(end)?.text in LINKS)
                i = end
                continue
            }
            if (tok.number != null || !tok.text[0].isLetter() || tok.text in SEPARATORS) {
                // "Clean and jerk" is one exercise.
                val joined = tok.text == "and" && run.lastOrNull()?.word == "clean" && t.getOrNull(i + 1)?.word == "jerk"
                if (joined) run += tok
                else if (tok.number != null && t.getOrNull(i + 1)?.word in setOf("arm", "leg", "handed", "legged", "degree", "armed")) run += tok
                else {
                    flush(nextToSets = false)
                    out += Break
                }
            } else run += tok
            i++
        }
        flush(nextToSets = false)
        return out
    }

    private class Word(val text: String, val range: IntRange)

    /** Splits a stretch of words into the fewest exercises that explain the most of it. */
    private fun exercises(run: List<Tok>, index: ExerciseLexicon.Index, nextToSets: Boolean, ignored: MutableList<IntRange>): List<Item> {
        val singulars = run.map { tok ->
            val w = if (tok.number != null) tok.text else tok.word
            if (w in index.vocabulary || tok.text in FILLER || w in FILLER || tok.number != null) w else index.correct(w) ?: w
        }
        val words = ExerciseLexicon.canon(singulars).mapNotNull { c ->
            val said = run[c.from.first].text
            val single = c.from.first == c.from.last
            if (single && (said in FILLER || c.word in FILLER)) null
            else Word(c.word, run[c.from.first].range.first..run[c.from.last].range.last)
        }
        if (words.isEmpty()) return emptyList()

        val n = words.size
        val best = DoubleArray(n + 1) { if (it == 0) 0.0 else Double.MAX_VALUE }
        val from = IntArray(n + 1)
        val matchAt = arrayOfNulls<List<ExerciseLexicon.Match>>(n + 1)
        for (end in 1..n) {
            best[end] = best[end - 1] + SKIPPED
            from[end] = end - 1
            matchAt[end] = null
            for (start in maxOf(0, end - LONGEST) until end) {
                val span = words.subList(start, end).map { it.text }
                if (span.toSet().size != span.size) continue
                val matches = index.matches(span)
                if (matches.isEmpty()) continue
                val dangling = if (end < n && span.last() in ExerciseLexicon.leadingWords) 0.6 else 0.0
                val cost = best[start] + 1 + matches.first().cost + dangling
                if (cost < best[end]) {
                    best[end] = cost
                    from[end] = start
                    matchAt[end] = matches
                }
            }
        }

        val parts = mutableListOf<Triple<Int, Int, List<ExerciseLexicon.Match>?>>()
        var end = n
        while (end > 0) {
            parts += Triple(from[end], end, matchAt[end])
            end = from[end]
        }
        parts.reverse()
        fun rangeOf(a: Int, b: Int) = words[a].range.first..words[b - 1].range.last
        if (parts.all { it.third == null }) {
            val whole = rangeOf(0, n)
            val meant = words.any { it.text in ExerciseLexicon.headWords }
            if (!nextToSets && !meant) {
                ignored += whole
                return emptyList()
            }
            return listOf(Found(whole, null, guesses(words.map { it.text }, index), sure = false))
        }
        // Words next to a match that it doesn't explain ("zercher squat") make it a guess, and stay visible on the card.
        val items = mutableListOf<Item>()
        var pending: Int? = null
        parts.forEachIndexed { k, (a, b, matches) ->
            if (matches == null) {
                if (pending == null) pending = a
                return@forEachIndexed
            }
            val start = pending ?: a
            var stop = b
            if ((k + 1 until parts.size).all { parts[it].third == null }) stop = n
            val top = matches.first()
            val extra = start < a || stop > b
            items += Found(
                rangeOf(start, stop), top,
                matches.drop(1).take(ALTERNATIVES).map { it.exercise.id },
                sure = top.sure && !extra,
            )
            pending = null
        }
        return items
    }

    /** Suggestions when no exercise fits: the ones sharing the most words with what was said. */
    private fun guesses(said: List<String>, index: ExerciseLexicon.Index): List<String> {
        val s = said.toSet()
        return index.names.map { n -> n to n.words.count { it in s } * 2 + n.equipment.count { it in s } }
            .filter { it.second >= 2 }
            .sortedWith(compareByDescending<Pair<ExerciseLexicon.Name, Int>> { it.second }.thenBy { it.first.rank })
            .map { it.first.exercise.id }.distinct().take(ALTERNATIVES)
    }

    // ---- Which sets belong to which exercise ----

    private fun attach(items: List<Item>) {
        items.forEachIndexed { i, item ->
            if (item !is Sets) return@forEachIndexed
            val before = items.subList(0, i)
            val after = items.subList(i + 1, items.size)
            val prev = before.lastOrNull { it is Found } as Found?
            val next = after.firstOrNull { it is Found } as Found?
            val prevClose = before.lastOrNull() is Found
            val nextClose = after.firstOrNull() is Found
            val p = item.p
            fun give(f: Found, back: Boolean) {
                if (f.p.isEmpty) f.cameFromAfter = back
                f.p = f.p.or(p)
            }
            when {
                item.each -> {
                    val earlier = before.filterIsInstance<Found>()
                    val open = earlier.filter { it.p.accepts(p) && it.p.or(p) != it.p }
                    if (open.isNotEmpty() && !(item.linksForward && nextClose)) open.forEach { give(it, back = true) }
                    else after.filterIsInstance<Found>().forEach { if (it.p.isEmpty) give(it, back = false) }
                }
                // "Rest 90 seconds between sets" at the end is about everything before it.
                p.onlyExtras && p.weightKg == null -> before.filterIsInstance<Found>().filter { it.p.restSeconds == null }.forEach { it.p = it.p.or(p) }
                item.linksForward && nextClose -> give(next!!, back = false)
                prevClose && prev!!.p.accepts(p) -> give(prev, back = true)
                nextClose -> give(next!!, back = false)
                prev != null && prev.p.accepts(p) -> give(prev, back = true)
                next != null -> give(next, back = false)
            }
        }
    }

    /**
     * An exercise nobody gave sets to shares its neighbour's: in "squats, lunges and leg press 3x10" all three get
     * 3x10, and so do all in "3 sets of 10 of squats, lunges and leg press". Weights are never shared.
     */
    private fun inherit(found: List<Found>) {
        fun share(p: Prescription) = p.copy(weightKg = null)
        for (i in 1..found.lastIndex) {
            val prev = found[i - 1]
            if (found[i].p.onlyExtras && !prev.p.onlyExtras && !prev.cameFromAfter) found[i].p = found[i].p.or(share(prev.p))
        }
        for (i in found.lastIndex - 1 downTo 0) {
            val next = found[i + 1]
            if (found[i].p.onlyExtras && !next.p.onlyExtras && next.cameFromAfter) {
                found[i].p = found[i].p.or(share(next.p))
                found[i].cameFromAfter = true
            }
        }
    }

    private const val SKIPPED = 10.0
    private const val LONGEST = 7
    private const val ALTERNATIVES = 6
}
