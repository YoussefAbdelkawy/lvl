package lvl.game.core

import kotlin.math.max
import kotlin.math.min

/** The five combat stats as the run sees them: today's levels, after buffs and debuffs. */
data class HunterStats(val str: Int, val vit: Int, val agi: Int, val sta: Int, val sense: Int)

/**
 * What the stats do in a fight. Ported from the combat demo Master chose (`derive` in gate-prototype.html), with
 * distances converted at about 30 demo pixels per tile.
 */
data class Derived(
    val maxHp: Int,
    val damage: Float,
    /** Tiles per second. */
    val speed: Float,
    val dodgeCooldown: Float,
    val critChance: Float,
    /** Energy per second. */
    val energyRegen: Float,
    /** Multiplies Shield Bash and Ground Slam. */
    val skillPower: Float,
    /** Multiplies damage against armoured enemies. Low STR bounces off Brutes. */
    val armorBreak: Float,
    /** Multiplies how long a Caster's blast takes to land. SENSE reads enemy tells (spec §5). */
    val tellTime: Float = 1f,
) {
    companion object {
        fun of(s: HunterStats) = Derived(
            maxHp = 600 + s.vit.coerceAtLeast(0) * 40,
            damage = 20f + s.str.coerceAtLeast(0) * 2.2f,
            speed = Movement.speed(s.agi),
            dodgeCooldown = max(0.45f, 1.4f - s.agi.coerceAtLeast(0) * 0.03f),
            critChance = min(0.6f, 0.05f + s.agi.coerceAtLeast(0) * 0.012f),
            energyRegen = 6f + s.sta.coerceAtLeast(0) * 0.7f,
            skillPower = 1f + s.sense.coerceAtLeast(0) * 0.02f,
            armorBreak = min(1.3f, 0.45f + s.str.coerceAtLeast(0) * 0.03f),
            tellTime = min(1.5f, 1f + s.sense.coerceAtLeast(0) * 0.012f),
        )
    }
}

/**
 * How hard a gate rank hits. E is tuned so a brand-new hunter (all stats near 0) can clear it with some care;
 * C is a little above the demo's numbers, so each rank is a real step (GateBoard.recommended). B to S arrive in
 * later phases.
 */
val GateRank.foeHealth: Float
    get() = when (this) {
        GateRank.E -> 1.0f
        GateRank.D -> 0.75f
        GateRank.C -> 1.3f
        GateRank.B -> 1.7f
        GateRank.A -> 2.3f
        GateRank.S -> 3f
    }

/** The boss is the long fight; at low ranks it's scaled down further so an E gate stays a few minutes. */
val GateRank.bossHealth: Float
    get() = when (this) {
        GateRank.E -> 0.45f
        GateRank.D -> 0.7f
        else -> foeHealth
    }

val GateRank.foeDamage: Float
    get() = when (this) {
        GateRank.E -> 0.5f
        GateRank.D -> 0.8f
        GateRank.C -> 1.15f
        GateRank.B -> 1.4f
        GateRank.A -> 1.7f
        GateRank.S -> 2.3f
    }

/** Player-side tuning that isn't a stat. */
object Moves {
    const val HUNTER_RADIUS = 0.4f
    const val ATTACK_RANGE = 2.1f
    const val ATTACK_INTERVAL = 0.5f
    const val DASH_TIME = 0.18f
    const val DASH_SPEED_FACTOR = 3.2f
    const val INVULNERABLE_TIME = 0.32f
    const val PERFECT_WINDOW = 0.22f
    const val SLOW_MO_TIME = 0.9f
    const val SLOW_MO_SCALE = 0.35f
    const val PERFECT_ENERGY = 15f
    const val MAX_ENERGY = 100f
    const val START_ENERGY = 60f

    const val BASH_RANGE = 3.2f
    const val BASH_HALF_ANGLE = (Math.PI / 3.2).toFloat()
    const val BASH_MULTIPLIER = 2.2f
    const val BASH_STAGGER = 0.7f

    const val SLAM_RADIUS = 4.2f
    const val SLAM_MULTIPLIER = 3f

    const val CLEAVE_RADIUS = 2.8f
    const val CLEAVE_MULTIPLIER = 2.0f
    const val CLEAVE_KNOCKBACK = 1.0f

    const val LUNGE_LENGTH = 5f
    const val LUNGE_WIDTH = 0.6f
    const val LUNGE_MULTIPLIER = 1.8f
    /** Long enough to cover [LUNGE_LENGTH] at a normal hunter's dash speed. */
    const val LUNGE_TIME = 0.3f

    const val FANGS_RANGE = 2.8f
    const val FANGS_MULTIPLIER = 1.6f
    const val FANGS_EXTRA_CRIT = 0.25f

    const val SECOND_WIND_HEAL = 0.15f
    const val IRON_SKIN_TIME = 4f
    const val IRON_SKIN_SHARE = 0.5f
    const val STILLNESS_RADIUS = 5f
    const val STILLNESS_TIME = 3f
    const val STILLNESS_SCALE = 0.5f
    const val MARK_TIME = 6f
    const val MARK_MULTIPLIER = 1.5f

    /** The choice room's shrine heals this share of max HP, once. */
    const val SHRINE_HEAL = 0.35f
}
