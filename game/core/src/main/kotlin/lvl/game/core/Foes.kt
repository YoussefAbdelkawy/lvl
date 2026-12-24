package lvl.game.core

/**
 * Enemy archetypes from the spec's "enemy types vs stats" table. Numbers are the demo's, in tiles.
 * Skirmisher tests AGI (dodge the lunge), Brute tests STR (armour), the Warden tests everything.
 * Swarm (VIT) comes in packs that chip away at you; Caster (SENSE) drops telegraphed blasts from range, and
 * SENSE gives you longer to read them. Attrition (STA) is still to come.
 */
enum class FoeKind(
    val radius: Float,
    val health: Int,
    /** Tiles per second while walking. */
    val speed: Float,
    val armored: Boolean,
    val boss: Boolean = false,
) {
    SKIRMISHER(radius = 0.37f, health = 130, speed = 4.2f, armored = false),
    BRUTE(radius = 0.73f, health = 460, speed = 1.8f, armored = true),
    SWARM(radius = 0.26f, health = 48, speed = 3.6f, armored = false),
    CASTER(radius = 0.42f, health = 170, speed = 2.4f, armored = false),
    WARDEN(radius = 1.27f, health = 2600, speed = 2.1f, armored = true, boss = true),

    /** The Hunt's one big monster: a bigger, slower Warden that calls its pack twice. */
    BEHEMOTH(radius = 1.6f, health = 7000, speed = 1.9f, armored = false, boss = true),
}

enum class FoeState {
    /** Rising out of the rift: harmless and not yet moving. */
    SPAWNING,
    MOVE,

    /** Telegraphing an attack. The renderer draws the warning from [Foe.attack] and [Foe.timer]. */
    WIND,
    LUNGE,
    CHARGE,
    RECOVER,
}

enum class FoeAttack { LUNGE, SLAM, CHARGE, BITE, CAST }

class Foe(val id: Int, val kind: FoeKind, var x: Float, var y: Float, val maxHp: Int, val elite: Boolean) {
    var hp = maxHp
    var state = FoeState.SPAWNING
    var timer = SPAWN_TIME
    var attack: FoeAttack? = null

    /** Locked direction of a lunge or charge, or a Caster's target point. */
    var aimX = 0f
    var aimY = 0f
    var hitDone = false

    /** Seconds left of Stillness (half speed) and Hunter's Mark (+50% damage taken). */
    var slowed = 0f
    var marked = 0f

    /** Seconds left of the white hit flash. */
    var flash = 0f

    /** Boss only: time to the next attack, and which one. */
    var cooldown = 1.2f
    var nextAttack = FoeAttack.SLAM

    internal var repathIn = 0f
    internal var waypoint: Pair<Float, Float>? = null

    val alive get() = hp > 0
    val radius get() = kind.radius

    /** How far this enemy's slam reaches (Brute, Warden or Behemoth). */
    val slamRadius
        get() = when (kind) {
            FoeKind.WARDEN -> WARDEN_SLAM_RADIUS
            FoeKind.BEHEMOTH -> BEHEMOTH_SLAM_RADIUS
            else -> BRUTE_SLAM_RADIUS
        }

    /** 0 when the telegraph starts, 1 when it lands. */
    val windProgress: Float
        get() = if (state != FoeState.WIND) 0f else 1f - (timer / windTotal).coerceIn(0f, 1f)

    internal var windTotal = 1f

    internal fun windUp(attack: FoeAttack, time: Float) {
        state = FoeState.WIND
        this.attack = attack
        timer = time
        windTotal = time
    }

    companion object {
        const val SPAWN_TIME = 0.6f

        // Skirmisher
        const val SK_LUNGE_RANGE = 4f
        const val SK_WIND = 0.45f
        const val SK_LUNGE_TIME = 0.28f
        const val SK_LUNGE_SPEED = 14.3f
        const val SK_RECOVER = 0.8f
        const val SK_DAMAGE = 60

        // Brute
        const val BRUTE_RANGE = 2.3f
        const val BRUTE_WIND = 0.95f
        const val BRUTE_SLAM_RADIUS = 2.8f
        const val BRUTE_RECOVER = 1f
        const val BRUTE_DAMAGE = 160

        // Swarm: three to a pack, a quick bite on contact
        const val SWARM_PACK = 3
        const val SWARM_WIND = 0.3f
        const val SWARM_REACH = 0.35f
        const val SWARM_RECOVER = 0.7f
        const val SWARM_DAMAGE = 30

        // Caster: keeps its distance and drops a blast where you stand
        const val CASTER_FAR = 7f
        const val CASTER_NEAR = 3.5f
        const val CASTER_WIND = 0.9f
        const val CASTER_RADIUS = 1.7f
        const val CASTER_RECOVER = 1.5f
        const val CASTER_DAMAGE = 120

        // Warden
        const val WARDEN_KEEP = 3f
        const val WARDEN_SLAM_RANGE = 5.3f
        const val WARDEN_SLAM_WIND = 1.1f
        const val WARDEN_SLAM_RADIUS = 4.5f
        const val WARDEN_SLAM_DAMAGE = 220
        const val WARDEN_CHARGE_WIND = 0.75f
        const val WARDEN_CHARGE_TIME = 0.55f
        const val WARDEN_CHARGE_SPEED = 15.7f
        const val WARDEN_CHARGE_DAMAGE = 180
        const val WARDEN_CHARGE_LENGTH = 8.7f
        const val WARDEN_RECOVER_SLAM = 1.1f
        const val WARDEN_RECOVER_CHARGE = 0.9f

        // Behemoth: the Warden's moves, bigger, and a pack at 2/3 and 1/3 health
        const val BEHEMOTH_SLAM_RADIUS = 5f
        const val BEHEMOTH_SLAM_DAMAGE = 170
    }
}
