package lvl.core.stats

import lvl.core.model.Equipment
import lvl.core.model.Exercise

/**
 * What people call exercises. The catalogue says "Cable Bar Lateral Pulldown" and "Lever Seated Fly"; people say
 * "lat pulldown" and "pec deck". Words are first brought to one form ([canon]), so an exercise only needs a nickname
 * here when its own name doesn't already contain what people say.
 */
internal object ExerciseLexicon {
    /** Nicknames by catalogue id, without equipment. Order matters: for a tie ("curls"), the earlier line wins. */
    private val NICKNAMES: List<Pair<String, List<String>>> = listOf(
        "og:0025" to listOf("bench press", "bench", "flat bench press"),
        "og:0289" to listOf("bench press", "chest press", "flat bench press"),
        "og:0576" to listOf("chest press"),
        "og:0047" to listOf("incline bench press"),
        "og:0314" to listOf("incline bench press", "incline chest press"),
        "og:0033" to listOf("decline bench press"),
        "og:0308" to listOf("fly", "chest fly"),
        "og:0188" to listOf("fly", "chest fly", "crossover"),
        "og:8141" to listOf("crossover"),
        "og:0596" to listOf("fly", "chest fly", "pecdeck"),
        "og:0251" to listOf("dip", "chest dip"),
        "og:1755" to listOf("weighted dip"),
        "og:1399" to listOf("bench dip"),
        "og:0043" to listOf("squat", "back squat"),
        "og:0032" to listOf("deadlift", "conventional deadlift"),
        "og:0085" to listOf("romanian deadlift", "stiff leg deadlift"),
        "og:0027" to listOf("row", "bentover row"),
        "og:0292" to listOf("singlearm row", "row"),
        "og:0861" to listOf("row", "seated row"),
        "og:1350" to listOf("row", "seated row"),
        "og:1351" to listOf("tbar row"),
        "og:9698" to listOf("chest supported row"),
        "og:0150" to listOf("lat pulldown", "pulldown", "wide grip lat pulldown"),
        "og:1047" to listOf("close grip lat pulldown"),
        "og:0238" to listOf("straight arm lat pulldown"),
        "og:5473" to listOf("neutral grip pullup"),
        "og:5609" to listOf("facepull"),
        "og:0095" to listOf("shrug"),
        "og:0406" to listOf("shrug"),
        "og:1162" to listOf("overhead press", "shoulder press", "military press"),
        "og:0405" to listOf("shoulder press", "overhead press"),
        "og:0603" to listOf("overhead press"),
        "og:0766" to listOf("overhead press"),
        "og:2137" to listOf("arnold press"),
        "og:0334" to listOf("lateral raise"),
        "og:0310" to listOf("front raise"),
        "og:2487" to listOf("rear delt fly", "reverse fly", "rear delt raise", "rear delt"),
        "og:0602" to listOf("rear delt fly", "reverse pecdeck"),
        "og:0294" to listOf("curl", "bicep curl"),
        "og:0031" to listOf("bicep curl"),
        "og:0868" to listOf("bicep curl"),
        "og:0313" to listOf("hammer curl"),
        "og:0297" to listOf("concentration curl"),
        "og:0070" to listOf("preacher curl"),
        "og:0201" to listOf("pushdown", "tricep pushdown", "tricep extension"),
        "og:0200" to listOf("rope pushdown", "rope tricep pushdown", "rope tricep extension"),
        "og:0194" to listOf("overhead extension", "overhead rope extension"),
        "og:2188" to listOf("overhead tricep extension"),
        "og:5873" to listOf("lying tricep extension"),
        "og:0333" to listOf("tricep kickback"),
        "og:0860" to listOf("glute kickback"),
        "og:0369" to listOf("wrist curl"),
        "og:1760" to listOf("goblet squat"),
        "og:5516" to listOf("hack squat"),
        "og:2224" to listOf("leg press"),
        "og:0585" to listOf("leg extension"),
        "og:0586" to listOf("leg curl", "lying leg curl"),
        "og:0336" to listOf("lunge"),
        "og:2290" to listOf("bulgarian split squat", "split squat", "bulgarian"),
        "og:0431" to listOf("stepup"),
        "og:1757" to listOf("singleleg romanian deadlift"),
        "og:1060" to listOf("hip thrust"),
        "og:1409" to listOf("glute bridge", "hip bridge"),
        "og:1206" to listOf("pull through"),
        "og:0597" to listOf("hip abduction", "abductor", "abduction"),
        "og:0598" to listOf("hip adduction", "adductor", "adduction"),
        "og:7746" to listOf("nordic curl", "nordic"),
        "og:0605" to listOf("calf raise", "standing calf raise"),
        "og:0594" to listOf("seated calf raise"),
        "og:1391" to listOf("calf press"),
        "og:10168" to listOf("squat", "air squat"),
        "og:2984" to listOf("pistol squat"),
        "og:0274" to listOf("crunch"),
        "og:0175" to listOf("crunch"),
        "og:0472" to listOf("leg raise"),
        "og:0620" to listOf("lying leg raise"),
        "og:9819" to listOf("knee raise"),
        "og:0857" to listOf("abwheel"),
        "og:0463" to listOf("plank"),
        "og:1202" to listOf("pallof press"),
        "og:1014" to listOf("vup"),
        "og:3419" to listOf("l sit"),
        "og:5287" to listOf("clean", "squat clean"),
        "og:5704" to listOf("power clean"),
        "og:1533" to listOf("snatch"),
        "og:1538" to listOf("jerk"),
        "og:3305" to listOf("thruster"),
        "og:0549" to listOf("swing"),
        "og:1354" to listOf("ball slam", "slam"),
        "og:4428" to listOf("sled push"),
        "og:9939" to listOf("sled pull"),
        "og:4242" to listOf("broad jump"),
        "og:3556" to listOf("high knee"),
        "og:3021" to listOf("scap pushup"),
        "lvl:running" to listOf("run", "treadmill"),
        "lvl:rowing-machine" to listOf("rowing"),
        "lvl:cycling" to listOf("cycle"),
        "lvl:elliptical" to listOf("cross trainer"),
    )

    /** Words said together, brought to one form. Applied after [singular], longest first. */
    private val PHRASES: List<Pair<List<String>, List<String>>> = listOf(
        "pull up" to "pullup", "chin up" to "chinup", "push up" to "pushup", "press up" to "pushup", "sit up" to "situp",
        "step up" to "stepup", "v up" to "vup", "push down" to "pushdown", "press down" to "pushdown", "pressdown" to "pushdown",
        "pull down" to "pulldown", "pull over" to "pullover", "kick back" to "kickback", "dead lift" to "deadlift",
        "cross over" to "crossover", "bent over" to "bentover", "face pull" to "facepull", "hyper extension" to "hyperextension",
        "back extension" to "hyperextension", "one arm" to "singlearm", "single arm" to "singlearm", "1 arm" to "singlearm",
        "one leg" to "singleleg", "single leg" to "singleleg", "1 leg" to "singleleg", "one legged" to "singleleg",
        "single legged" to "singleleg", "one handed" to "singlearm", "two arm" to "", "45 degree" to "", "90 degree" to "",
        "dumb bell" to "dumbbell", "bar bell" to "barbell", "kettle bell" to "kettlebell", "body weight" to "bodyweight",
        "t bar" to "tbar", "ez bar" to "ez", "ez barbell" to "ez", "easy bar" to "ez", "trap bar" to "trapbar", "hex bar" to "trapbar",
        "smith machine" to "smith", "clean and jerk" to "clean jerk", "rdl" to "romanian deadlift", "ohp" to "overhead press",
        "db" to "dumbbell", "bb" to "barbell", "kb" to "kettlebell", "bw" to "bodyweight", "lever" to "machine",
        "skull crusher" to "lying tricep extension", "skullcrusher" to "lying tricep extension",
        "french press" to "overhead tricep extension", "pec deck" to "pecdeck", "pec dec" to "pecdeck", "pec fly" to "chest fly",
        "hamstring curl" to "leg curl", "ham curl" to "leg curl", "nordic hamstring curl" to "nordic curl",
        "quad extension" to "leg extension", "knee extension" to "leg extension", "side raise" to "lateral raise",
        "side lateral raise" to "lateral raise", "lat raise" to "lateral raise", "lateral pulldown" to "lat pulldown",
        "bar lateral pulldown" to "lat pulldown", "side lateral" to "lateral raise", "delt raise" to "lateral raise",
        "rear delt raise" to "rear delt fly", "reverse delt fly" to "rear delt fly",
        "rowing machine" to "rowing", "row machine" to "rowing", "rower" to "rowing", "row erg" to "rowing",
        "stair master" to "stairclimber", "stairmaster" to "stairclimber", "stair climber" to "stairclimber", "stair" to "stairclimber",
        "assault bike" to "assaultbike", "air bike" to "assaultbike", "jump rope" to "jumprope", "skipping rope" to "jumprope",
        "skipping" to "jumprope", "ab wheel" to "abwheel", "ab roller" to "abwheel", "ab wheel rollout" to "abwheel", "ab rollout" to "abwheel",
        "battle rope" to "battlerope", "battling rope" to "battlerope", "farmer walk" to "farmerwalk", "farmer carry" to "farmerwalk",
        "farmer" to "farmerwalk", "wall sit" to "wallsit", "sit wall" to "wallsit", "box jump" to "boxjump", "jump box" to "boxjump",
        "mountain climber" to "mountainclimber", "side plank" to "sideplank",
        "calf press on leg press" to "calf press", "leg raise flat bench" to "leg raise", "good morning" to "goodmorning", "jumping jack" to "jumpingjack",
        "jumping squat" to "jump squat", "stiff legged" to "stiff leg", "exercise bike" to "cycle", "stationary bike" to "cycle",
        "bike" to "cycle", "biking" to "cycle", "cycling" to "cycle", "running" to "run", "jog" to "run", "jogging" to "run",
        "walking" to "walk", "swimming" to "swim", "hiking" to "hike", "calve" to "calf",
        "shoulder width" to "", "raised" to "raise", "benching" to "bench press", "squatting" to "squat", "deadlifting" to "deadlift",
    ).map { (from, to) -> from.split(' ') to to.split(' ').filter { it.isNotEmpty() } }.sortedByDescending { it.first.size }

    private val phraseByFirst = PHRASES.groupBy { it.first.first() }

    /** Words in catalogue names that nobody says and that tell exercises apart from nothing. */
    private val NAME_NOISE = setOf("with", "attachment", "to", "from", "on", "the", "of", "hand", "sled", "over", "floor", "flat", "deficit")

    private val EQUIPMENT_WORDS = mapOf(
        Equipment.BARBELL to setOf("barbell"), Equipment.EZ_BAR to setOf("ez", "barbell"), Equipment.TRAP_BAR to setOf("trapbar"),
        Equipment.DUMBBELL to setOf("dumbbell"), Equipment.KETTLEBELL to setOf("kettlebell"), Equipment.CABLE to setOf("cable"),
        Equipment.MACHINE to setOf("machine"), Equipment.SMITH to setOf("smith"), Equipment.BAND to setOf("band"),
        Equipment.BODYWEIGHT to setOf("bodyweight"), Equipment.OTHER to emptySet(), Equipment.NONE to emptySet(),
    )
    val equipmentWords: Set<String> = EQUIPMENT_WORDS.values.flatten().toSet()

    /** Words that open an exercise name rather than end one: "bench press, incline ..." belongs to what follows. */
    val leadingWords: Set<String> = equipmentWords + setOf(
        "incline", "decline", "seated", "standing", "lying", "front", "rear", "reverse", "close", "wide", "neutral", "singlearm",
        "singleleg", "weighted", "assisted", "hanging", "romanian", "sumo", "overhead", "leg", "chest", "shoulder", "lateral", "walk",
    )

    /** The noun of an exercise. On its own it can mean many things, but it shows that an exercise was meant. */
    val headWords: Set<String> = setOf(
        "press", "row", "curl", "raise", "fly", "extension", "squat", "deadlift", "lunge", "pulldown", "pushdown", "pullup", "chinup",
        "pushup", "dip", "crunch", "plank", "shrug", "kickback", "thrust", "bridge", "clean", "snatch", "jerk", "swing", "carry",
        "stretch", "jump", "rollout", "situp", "twist", "pull", "push", "hold", "slam",
    )

    private val IRREGULAR = mapOf(
        "ups" to "up", "abs" to "ab", "dbs" to "db", "flyes" to "fly", "flye" to "fly", "flys" to "fly", "calves" to "calf",
        "triceps" to "tricep", "biceps" to "bicep", "lats" to "lat", "deads" to "deadlift", "raising" to "raise", "delts" to "delt",
        "deltoid" to "delt", "pecs" to "pec", "scapula" to "scap", "bis" to "bicep", "tris" to "tricep",
    )

    fun singular(word: String): String {
        val w = word.removeSuffix("'s").replace("'", "")
        IRREGULAR[w]?.let { return it }
        return when {
            w.length <= 3 || w.endsWith("ss") || w.endsWith("us") -> w
            w.endsWith("ies") -> w.dropLast(3) + "y"
            w.endsWith("sses") || w.endsWith("ches") || w.endsWith("shes") || w.endsWith("xes") -> w.dropLast(2)
            w.endsWith("s") -> w.dropLast(1)
            else -> w
        }
    }

    /** A word in its one form, and which input words (by index) it came from. */
    data class Canon(val word: String, val from: IntRange)

    fun canon(singulars: List<String>): List<Canon> {
        val out = mutableListOf<Canon>()
        var i = 0
        while (i < singulars.size) {
            val hit = phraseByFirst[singulars[i]]?.firstOrNull { (from, _) ->
                i + from.size <= singulars.size && from.indices.all { singulars[i + it] == from[it] }
            }
            if (hit == null) {
                out += Canon(singulars[i], i..i)
                i++
            } else {
                val range = i until i + hit.first.size
                hit.second.forEach { out += Canon(it, range) }
                i += hit.first.size
            }
        }
        return out
    }

    private fun words(text: String): List<String> =
        Regex("[\\p{L}']+|\\d+").findAll(text.lowercase()).map { singular(it.value) }.toList()

    /** One way to say an exercise. [rank] breaks ties: lower is the more usual meaning. */
    class Name(val exercise: Exercise, val words: Set<String>, val equipment: Set<String>, val rank: Int, val full: Set<String>)

    class Match(val exercise: Exercise, val cost: Double, val sure: Boolean)

    /** The library with every way to say each exercise. Build it once per description. */
    class Index(library: List<Exercise>) {
        private val nicknameRank = NICKNAMES.withIndex().reversed().associate { (i, e) -> e.first to i }

        val names: List<Name> = library.flatMapIndexed { i, e ->
            val equipment = EQUIPMENT_WORDS.getValue(e.equipment)
            // The user's own exercises come first: they named them.
            val rank = if (e.custom) -1 else nicknameRank[e.id] ?: (NICKNAMES.size + i)
            val own = canon(words(e.name)).map { it.word }.filter { it !in NAME_NOISE }.toSet()
            val ownWords = (own - equipment).ifEmpty { own }
            val nick = if (e.custom) emptyList() else NICKNAMES.filter { it.first == e.id }.flatMap { it.second }.map { it.split(' ').toSet() }
            (nick + listOf(ownWords)).distinct().map { Name(e, it, equipment, rank, own) }
        }

        private val byWord: Map<String, List<Name>> =
            names.flatMap { n -> n.words.map { it to n } }.groupBy({ it.first }, { it.second })

        val vocabulary: Set<String> = byWord.keys + equipmentWords + PHRASES.flatMap { it.first }.filter { it.length > 3 }

        /** Every exercise [said] could mean, best first. */
        fun matches(said: Collection<String>): List<Match> {
            val s = said.toSet()
            val candidates = s.flatMap { byWord[it].orEmpty() }.distinct()
            return candidates.mapNotNull { n -> cost(s, n)?.let { (c, sure) -> Triple(n, c, sure) } }
                .sortedWith(compareBy({ it.second }, { it.first.rank }))
                .distinctBy { it.first.exercise.id }
                .map { Match(it.first.exercise, it.second, it.third) }
        }

        private fun cost(said: Set<String>, n: Name): Pair<Double, Boolean>? {
            val named = said.count { it in n.words }
            val rest = said.filter { it !in n.words }
            // Whatever isn't in the name has to be equipment.
            if (named == 0 || rest.any { it !in equipmentWords }) return null
            val wrongKit = rest.count { it !in n.equipment }
            val missing = n.words.size - named
            if (missing > 0 && named < 2) return null
            if (missing > 2 || missing >= named) return null
            // Saying the catalogue's own name word for word beats any nickname.
            val exact = if (said == n.full) -0.1 else 0.0
            return (missing * 0.5 + wrongKit * 2.0 + exact) to (missing == 0 && wrongKit == 0)
        }

        /** The known word a typo most likely meant, or null. The first letter has to be right. */
        fun correct(word: String): String? {
            if (word.length < 4) return null
            val limit = if (word.length >= 7) 2 else 1
            return vocabulary.asSequence()
                .filter { it.length >= 4 && it[0] == word[0] && kotlin.math.abs(it.length - word.length) <= limit }
                .map { it to distance(word, it) }
                .filter { it.second <= limit }
                .minWithOrNull(compareBy({ it.second }, { it.first }))?.first
        }
    }

    /** Edit distance that counts two swapped neighbours as one slip. */
    private fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..a.length) for (j in 1..b.length) {
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }
}
