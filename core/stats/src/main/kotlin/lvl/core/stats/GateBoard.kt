package lvl.core.stats

import kotlin.math.abs
import kotlin.random.Random

/**
 * Enemy families from the spec's "enemy types vs stats" table, as the board and the app see them. Each one is
 * easier for the stat that counters it, so every build is sometimes favoured and sometimes challenged.
 */
enum class Threat(val label: String, val counter: Stat, val hint: String) {
    BRUTE("Brutes", Stat.STR, "Armoured. Low STR bounces off."),
    SWARM("Swarms", Stat.VIT, "Packs of small biters that wear you down."),
    SKIRMISHER("Skirmishers", Stat.AGI, "Fast lunges. Dodge them."),
    CASTER("Casters", Stat.SENSE, "Hang back and drop blasts on you. SENSE gives you longer to see them coming."),
}

/** Gate formats (spec §8). Survival and the Crimson Rift come later. */
enum class GateFormat(val label: String, val blurb: String) {
    GATE("Gate", "Six rooms: fights, a shrine, an elite room and the Warden."),
    HUNT("Hunt", "One warm-up room, then a long fight with a Behemoth."),
    TOWER("Tower", "5 to 7 floors, each tougher. Pick 1 of 3 buffs after every floor."),
    AWAKENING("Awakening", "Your first Gate: a short guided run that ends with a first gear drop."),
}

/** How a gate compares with your Power Rating. */
enum class Badge(val label: String) { GREEN("Ready"), YELLOW("Risky"), RED("Too strong") }

/** One gate on today's board. Same seed, rank and threats give the same gate for everyone. */
data class BoardGate(val seed: Long, val rank: Char, val threats: List<Threat>, val format: GateFormat = GateFormat.GATE) {
    fun badge(power: Int) = GateBoard.badge(rank, power)
}

/**
 * The daily Gate Board (spec §8, Phase 2 M6): 3 to 5 gates that re-roll each day, ranks E to C, each mixing 2 or 3
 * enemy families. Gates are compared with your Power Rating (today's five gate stats added up, buffs and gear
 * included), never your Hunter Rank. You can attempt anything.
 */
object GateBoard {
    /** Ranks Phase 2 ships. B to S come later. */
    const val RANKS = "EDC"

    /**
     * The Power Rating at which a rank turns green. Tuned with the autopilot bot on 8 seeds and 4 enemy mixes
     * (Dec 2026): at these totals, all five stats equal, it clears 7 or 8 of 8 gates of that rank with any mix.
     * At 75% it clears roughly half to most, and well below that it mostly dies. A person plays less efficiently
     * than the bot, so green is a fair "ready", not a promise.
     */
    fun recommended(rank: Char): Int = when (rank.uppercaseChar()) {
        'E' -> 30
        'D' -> 60
        'C' -> 120
        'B' -> 200
        'A' -> 300
        else -> 450
    }

    fun power(stats: IntArray): Int = stats.sumOf { it.coerceAtLeast(0) }

    fun badge(rank: Char, power: Int): Badge {
        val need = recommended(rank)
        return when {
            power >= need -> Badge.GREEN
            // E is never red: it's where a brand-new hunter starts.
            power * 4 >= need * 3 || rank.uppercaseChar() == 'E' -> Badge.YELLOW
            else -> Badge.RED
        }
    }

    /**
     * Today's board. It always holds a gate at the highest rank you're green for, and one rank above that when
     * there is one, so there's always a safe pick and a stretch. The rest are random ranks you're ready for, and
     * the stretch rank too once it's only yellow.
     */
    fun today(epochDay: Long, power: Int): List<BoardGate> {
        val rng = Random(epochDay * 7919 + 17)
        val size = 3 + rng.nextInt(3)
        val greenIndex = RANKS.indexOfLast { badge(it, power) == Badge.GREEN }.coerceAtLeast(0)
        // A brand-new hunter (not green anywhere yet) gets an all-E board.
        val topIndex = if (badge('E', power) != Badge.GREEN) 0 else (greenIndex + 1).coerceAtMost(RANKS.lastIndex)
        val ranks = buildList {
            add(RANKS[greenIndex])
            if (topIndex != greenIndex) add(RANKS[topIndex])
            // Fill with ranks you're ready for, plus the stretch rank only once it's merely risky.
            val fillTop = if (badge(RANKS[topIndex], power) == Badge.RED) greenIndex else topIndex
            while (size > this.size) add(RANKS[rng.nextInt(fillTop + 1)])
        }.sortedBy { RANKS.indexOf(it) }
        // Most days one gate is a Hunt and one is a Tower; the rest are classic Gates.
        val huntAt = if (rng.nextFloat() < 0.7f) rng.nextInt(ranks.size) else -1
        val towerAt = if (rng.nextFloat() < 0.6f) rng.nextInt(ranks.size).takeIf { it != huntAt } ?: -1 else -1
        return ranks.mapIndexed { i, rank ->
            val count = if (rng.nextFloat() < 0.4f) 3 else 2
            val threats = Threat.entries.shuffled(rng).take(count).sortedBy { it.ordinal }
            val format = when (i) {
                huntAt -> GateFormat.HUNT
                towerAt -> GateFormat.TOWER
                else -> GateFormat.GATE
            }
            BoardGate(seed = abs(epochDay * 1_000_003 + i * 7_777 + 1) + 1, rank = rank, threats = threats, format = format)
        }
    }

    /**
     * The Awakening (spec "First session"): a short guided E gate of Skirmishers and one Brute, offered until you've
     * run your first gate. Clearing it gives your first gear.
     */
    val AWAKENING = BoardGate(seed = 1L, rank = 'E', threats = listOf(Threat.SKIRMISHER, Threat.BRUTE), format = GateFormat.AWAKENING)

    /**
     * Hidden adaptive difficulty within a rank (spec §8): 0.85 to 1.15. Each recent loss at the rank eases it a
     * little and each clear tightens it a little, so a hunter on a losing streak isn't stuck and one who breezes
     * through still gets a fight. It never crosses ranks: an E hunter still can't beat a C gate.
     */
    fun difficulty(recent: List<Boolean>): Float {
        var d = 1f
        recent.takeLast(5).forEach { cleared -> d += if (cleared) 0.03f else -0.06f }
        return d.coerceIn(0.85f, 1.15f)
    }
}
