package lvl.game.core

import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import lvl.core.stats.GateFormat
import lvl.core.stats.Skill

/** Things the renderer shows once: numbers, rings, flashes. Drained every frame with [GateRun.drainEvents]. */
sealed interface CombatEvent {
    data class Damage(val x: Float, val y: Float, val amount: Int, val crit: Boolean) : CombatEvent
    data class HunterHurt(val amount: Int) : CombatEvent
    data class Ring(val x: Float, val y: Float, val radius: Float, val danger: Boolean) : CombatEvent
    data class Cone(val x: Float, val y: Float, val angle: Float) : CombatEvent
    data class Slash(val x: Float, val y: Float) : CombatEvent
    data class Text(val x: Float, val y: Float, val text: String, val important: Boolean = false) : CombatEvent
    data class FoeDied(val x: Float, val y: Float, val radius: Float) : CombatEvent
    data class RoomLocked(val room: Int) : CombatEvent
    data class RoomCleared(val room: Int) : CombatEvent

    /** A Tower floor is done: [GateRun.offer] holds three buffs to pick from. */
    data object BoonOffered : CombatEvent
    data object PerfectDodge : CombatEvent
    data object Healed : CombatEvent
    data object PortalOpened : CombatEvent
}

enum class RunState { RUNNING, DEAD, CLEARED }

class Hunter(var x: Float, var y: Float, val derived: Derived) {
    var hp = derived.maxHp.toFloat()
    var energy = Moves.START_ENERGY
    var faceX = 0f
    var faceY = 1f
    var attackIn = 0f
    var dodgeIn = 0f
    /** Cooldown left on skill 1 and skill 2. */
    val skillIn = FloatArray(2)
    /** Seconds left of Iron Skin. */
    var ironSkin = 0f
    var dashTime = 0f
    var dashX = 0f
    var dashY = 0f
    var invulnerable = 0f
    var invulnerableSince = -9f
    var hurtFlash = 0f
}

/**
 * One gate run, start to finish, as plain state and rules. The libGDX screen feeds it input and draws it; tests
 * drive it directly. Ported from the chosen combat demo; rooms lock while a fight is on, like the spec's beats.
 */
class GateRun(
    val gate: Gate,
    stats: HunterStats,
    /** Skill 1 (weapon) and skill 2 (relic). */
    val skills: List<Skill> = listOf(Skill.SHIELD_BASH, Skill.GROUND_SLAM),
    /** The enemy families this gate mixes (from the Gate Board). Brutes and Skirmishers by default. */
    val threats: List<FoeKind> = DEFAULT_THREATS,
    /** Hidden adaptive difficulty within the rank, 0.85 to 1.15: scales enemy health and damage. */
    val difficulty: Float = 1f,
) {
    /** What the stats do in this fight; Tower buffs change it as the run goes. */
    var derived = Derived.of(stats)
        private set
    val hunter = Hunter(gate.start.x + 0.5f, gate.start.y + 0.5f, derived)
    val foes = mutableListOf<Foe>()
    var state = RunState.RUNNING
        private set
    var time = 0f
        private set

    /** Real seconds of perfect-dodge slow motion left. */
    var slowMotion = 0f
        private set

    /** The fight room the hunter is locked in, if any. */
    var activeRoom: Room? = null
        private set
    val clearedRooms = mutableSetOf<Int>()
    val portalOpen get() = gate.rooms.last().index in clearedRooms
    val shrine: Point? = gate.rooms.firstOrNull { it.role == RoomRole.CHOICE }?.bounds?.let { Point(it.x + it.width / 2, it.y + it.height / 2) }
    var shrineUsed = false
        private set

    var damageDealt = 0
        private set
    var damageTaken = 0
        private set
    var perfectDodges = 0
        private set
    var kills = 0
        private set

    private val rng = Random(gate.seed xor 0x5EED_F0E5L)
    private val pathing = Pathing(gate.map)
    private val events = mutableListOf<CombatEvent>()
    private var nextFoeId = 0
    private var aidCalls = 0

    /** Doors close while a fight is on, for the hunter and the enemies alike. */
    val walkable: (Int, Int) -> Boolean = { x, y ->
        val t = gate.map[x, y]
        t.walkable && !(t == Tile.DOOR && activeRoom != null)
    }

    fun drainEvents(): List<CombatEvent> = events.toList().also { events.clear() }

    // ---- input ----

    /** Dash in the stick direction (or away from what you face), with a short invulnerability window. */
    fun dodge(moveX: Float, moveY: Float) {
        val h = hunter
        if (state != RunState.RUNNING || h.dodgeIn > 0f) return
        var dx = moveX
        var dy = moveY
        if (dx == 0f && dy == 0f) {
            dx = -h.faceX
            dy = -h.faceY
        }
        val m = hypot(dx, dy).takeIf { it > 0f } ?: 1f
        h.dashX = dx / m
        h.dashY = dy / m
        h.dashTime = Moves.DASH_TIME
        h.invulnerable = Moves.INVULNERABLE_TIME
        h.invulnerableSince = time
        h.dodgeIn = derived.dodgeCooldown
    }

    /** Use skill 1 (slot 0) or skill 2 (slot 1), if it is off cooldown and there is energy for it. */
    fun useSkill(slot: Int) {
        val h = hunter
        val skill = skills.getOrNull(slot) ?: return
        if (state != RunState.RUNNING || h.skillIn[slot] > 0f || h.energy < skill.cost) return
        h.energy -= skill.cost
        h.skillIn[slot] = skill.cooldown * (if (Boon.ECHO in boons) 0.75f else 1f)
        val power = derived.damage * derived.skillPower
        when (skill) {
            Skill.SHIELD_BASH -> {
                events += CombatEvent.Cone(h.x, h.y, atan2(h.faceY, h.faceX))
                for (f in targets()) {
                    val dx = f.x - h.x
                    val dy = f.y - h.y
                    val d = hypot(dx, dy)
                    if (d > Moves.BASH_RANGE + f.radius) continue
                    val angle = acos(((dx * h.faceX + dy * h.faceY) / (if (d > 0f) d else 1f)).coerceIn(-1f, 1f))
                    if (angle > Moves.BASH_HALF_ANGLE) continue
                    hit(f, power * Moves.BASH_MULTIPLIER, canCrit = true)
                    if (!f.kind.boss && f.state == FoeState.WIND) {
                        f.state = FoeState.RECOVER
                        f.timer = Moves.BASH_STAGGER
                        events += CombatEvent.Text(f.x, f.y + f.radius + 0.6f, "STAGGER")
                    }
                }
            }
            Skill.CLEAVE -> {
                events += CombatEvent.Ring(h.x, h.y, Moves.CLEAVE_RADIUS, danger = false)
                for (f in targets()) {
                    val d = dist(f.x, f.y, h.x, h.y)
                    if (d >= Moves.CLEAVE_RADIUS + f.radius) continue
                    hit(f, power * Moves.CLEAVE_MULTIPLIER, canCrit = true)
                    if (!f.kind.boss && d > 0f) {
                        val (nx, ny) = Movement.move(walkable, f.x, f.y, (f.x - h.x) / d * Moves.CLEAVE_KNOCKBACK, (f.y - h.y) / d * Moves.CLEAVE_KNOCKBACK, f.radius)
                        f.x = nx
                        f.y = ny
                    }
                }
            }
            Skill.PIERCING_LUNGE -> {
                // Everything on the line ahead is hit at once; then the hunter dashes along it, untouchable.
                val ex = h.x + h.faceX * Moves.LUNGE_LENGTH
                val ey = h.y + h.faceY * Moves.LUNGE_LENGTH
                for (f in targets()) {
                    if (segmentDistance(f.x, f.y, h.x, h.y, ex, ey) < f.radius + Moves.LUNGE_WIDTH) hit(f, power * Moves.LUNGE_MULTIPLIER, canCrit = true)
                }
                h.dashX = h.faceX
                h.dashY = h.faceY
                h.dashTime = Moves.LUNGE_TIME
                h.invulnerable = Moves.LUNGE_TIME + 0.1f
                h.invulnerableSince = -9f
                events += CombatEvent.Slash(h.x + h.faceX * 1.5f, h.y + h.faceY * 1.5f)
            }
            Skill.TWIN_FANGS -> {
                val f = nearestFoe()?.takeIf { dist(it.x, it.y, h.x, h.y) < Moves.FANGS_RANGE + it.radius } ?: run {
                    // Nothing in reach: the swing is refunded rather than wasted.
                    h.energy += skill.cost
                    h.skillIn[slot] = 0f
                    return
                }
                repeat(2) { hit(f, power * Moves.FANGS_MULTIPLIER, canCrit = true, extraCrit = Moves.FANGS_EXTRA_CRIT) }
                events += CombatEvent.Slash(f.x, f.y)
            }
            Skill.GROUND_SLAM -> {
                events += CombatEvent.Ring(h.x, h.y, Moves.SLAM_RADIUS, danger = false)
                for (f in targets()) {
                    if (dist(f.x, f.y, h.x, h.y) < Moves.SLAM_RADIUS + f.radius) hit(f, power * Moves.SLAM_MULTIPLIER, canCrit = true)
                }
            }
            Skill.SECOND_WIND -> {
                val heal = derived.maxHp * Moves.SECOND_WIND_HEAL * derived.skillPower
                h.hp = min(derived.maxHp.toFloat(), h.hp + heal)
                events += CombatEvent.Healed
                events += CombatEvent.Text(h.x, h.y + 1f, "+${heal.roundToInt()} HP")
            }
            Skill.IRON_SKIN -> {
                h.ironSkin = Moves.IRON_SKIN_TIME
                events += CombatEvent.Text(h.x, h.y + 1f, "IRON SKIN")
            }
            Skill.STILLNESS -> {
                events += CombatEvent.Ring(h.x, h.y, Moves.STILLNESS_RADIUS, danger = false)
                for (f in targets()) if (dist(f.x, f.y, h.x, h.y) < Moves.STILLNESS_RADIUS + f.radius) f.slowed = Moves.STILLNESS_TIME
            }
            Skill.HUNTERS_MARK -> {
                val f = nearestFoe() ?: run {
                    h.energy += skill.cost
                    h.skillIn[slot] = 0f
                    return
                }
                f.marked = Moves.MARK_TIME
                events += CombatEvent.Text(f.x, f.y + f.radius + 0.6f, "MARKED")
            }
        }
    }

    /** Skill 1 with the default loadout. Kept for tests and the keyboard. */
    fun bash() = useSkill(0)

    /** Skill 2 with the default loadout. */
    fun slam() = useSkill(1)

    private fun targets() = foes.filter { it.alive && it.state != FoeState.SPAWNING }

    // ---- simulation ----

    /** Advance by [realDt] seconds of wall time with the stick at (moveX, moveY), each in -1..1. */
    fun step(realDt: Float, moveX: Float, moveY: Float) {
        if (state != RunState.RUNNING) return
        // The run waits while a Tower buff is being picked.
        if (offer != null) return
        if (slowMotion > 0f) slowMotion -= realDt
        val dt = realDt * (if (slowMotion > 0f) Moves.SLOW_MO_SCALE else 1f)
        time += dt
        val h = hunter

        // Hunter movement.
        if (h.dashTime > 0f) {
            h.dashTime -= dt
            moveBody(h.dashX * derived.speed * Moves.DASH_SPEED_FACTOR * dt, h.dashY * derived.speed * Moves.DASH_SPEED_FACTOR * dt)
        } else if (moveX != 0f || moveY != 0f) {
            moveBody(moveX * derived.speed * dt, moveY * derived.speed * dt)
        }

        updateRooms()

        // Face the nearest enemy, else the way you're walking.
        val target = nearestFoe()
        if (target != null) {
            val m = dist(target.x, target.y, h.x, h.y).takeIf { it > 0f } ?: 1f
            h.faceX = (target.x - h.x) / m
            h.faceY = (target.y - h.y) / m
        } else if (moveX != 0f || moveY != 0f) {
            val m = hypot(moveX, moveY)
            h.faceX = moveX / m
            h.faceY = moveY / m
        }

        h.invulnerable -= dt
        h.dodgeIn -= dt
        h.skillIn[0] -= dt
        h.skillIn[1] -= dt
        h.ironSkin -= dt
        h.hurtFlash -= dt
        h.attackIn -= dt
        h.energy = min(Moves.MAX_ENERGY, h.energy + derived.energyRegen * dt)

        // Auto attack, as in the demo: you aim by moving, the System swings.
        if (target != null && h.attackIn <= 0f && dist(target.x, target.y, h.x, h.y) < Moves.ATTACK_RANGE + target.radius) {
            hit(target, derived.damage, canCrit = true)
            h.attackIn = Moves.ATTACK_INTERVAL
            events += CombatEvent.Slash(h.x + h.faceX * 0.9f, h.y + h.faceY * 0.9f)
        }

        for (f in foes.toList()) if (f.alive) updateFoe(f, dt)
        separateFoes()

        val dead = foes.filter { !it.alive }
        dead.forEach { events += CombatEvent.FoeDied(it.x, it.y, it.radius) }
        kills += dead.size
        if (Boon.BLOODLUST in boons && dead.isNotEmpty()) {
            h.hp = min(derived.maxHp.toFloat(), h.hp + derived.maxHp * 0.03f * dead.size)
        }
        foes.removeAll(dead.toSet())

        activeRoom?.let { room ->
            if (foes.isEmpty()) {
                clearedRooms += room.index
                activeRoom = null
                events += CombatEvent.RoomCleared(room.index)
                if (gate.format == GateFormat.TOWER && room.role != RoomRole.BOSS) {
                    offer = Boon.entries.filter { it !in boons }.shuffled(rng).take(3)
                    events += CombatEvent.BoonOffered
                }
                if (room.role == RoomRole.BOSS) {
                    events += CombatEvent.PortalOpened
                    events += CombatEvent.Text(gate.portal.x + 0.5f, gate.portal.y + 1.5f, "GATE CLEARED", important = true)
                }
            }
        }

        shrine?.let { s ->
            if (!shrineUsed && dist(h.x, h.y, s.x + 0.5f, s.y + 0.5f) < 0.9f) {
                shrineUsed = true
                h.hp = min(derived.maxHp.toFloat(), h.hp + derived.maxHp * Moves.SHRINE_HEAL)
                events += CombatEvent.Healed
                events += CombatEvent.Text(h.x, h.y + 1f, "+${(derived.maxHp * Moves.SHRINE_HEAL).roundToInt()} HP")
            }
        }

        if (h.hp <= 0f) {
            h.hp = 0f
            state = RunState.DEAD
        } else if (portalOpen && dist(h.x, h.y, gate.portal.x + 0.5f, gate.portal.y + 0.5f) < 0.8f) {
            state = RunState.CLEARED
        }
    }

    private fun moveBody(dx: Float, dy: Float) {
        // Sub-step so a dash can never tunnel through a wall.
        val steps = max(1, (hypot(dx, dy) / 0.3f).toInt() + 1)
        repeat(steps) {
            val (nx, ny) = Movement.move(walkable, hunter.x, hunter.y, dx / steps, dy / steps, Moves.HUNTER_RADIUS)
            hunter.x = nx
            hunter.y = ny
        }
    }

    private fun updateRooms() {
        if (activeRoom != null) return
        val h = hunter
        val r = Moves.HUNTER_RADIUS
        val room = gate.rooms.firstOrNull { room ->
            val b = room.bounds
            room.role in FIGHT_ROLES && room.index !in clearedRooms &&
                h.x - r >= b.x && h.x + r <= b.x + b.width && h.y - r >= b.y && h.y + r <= b.y + b.height
        } ?: return
        activeRoom = room
        spawnFor(room)
        events += CombatEvent.RoomLocked(room.index)
        if (gate.format == GateFormat.AWAKENING) {
            TUTORIAL.getOrNull(room.index - 1)?.let { events += CombatEvent.Text(h.x, h.y + 2.5f, it, important = true) }
        }
    }

    /** Tower buffs taken so far, and the three on offer after a floor (null while fighting). */
    val boons = mutableListOf<Boon>()
    var offer: List<Boon>? = null
        private set

    /** Take buff [index] of the current offer and carry on climbing. */
    fun choose(index: Int) {
        val boon = offer?.getOrNull(index) ?: return
        offer = null
        boons += boon
        derived = boon.apply(derived)
        if (boon == Boon.SECOND_HEART) hunter.hp = min(derived.maxHp.toFloat(), hunter.hp + derived.maxHp * 0.3f)
        events += CombatEvent.Text(hunter.x, hunter.y + 1.5f, boon.title.uppercase(), important = true)
    }

    /** Tower floors get 8% tougher each floor up. */
    private fun floorScale(room: Room) = if (gate.format == GateFormat.TOWER) 1f + 0.08f * (room.index - 1).coerceAtLeast(0) else 1f

    private val others = threats.filter { it != FoeKind.BRUTE && !it.boss }.ifEmpty { listOf(FoeKind.SKIRMISHER) }

    private fun other() = if (others.size == 1) others[0] else others[rng.nextInt(others.size)]

    private fun spawnFor(room: Room) {
        val points = room.spawns.shuffled(rng)
        fun add(kind: FoeKind, p: Point, elite: Boolean = false) {
            val awakening = if (gate.format == GateFormat.AWAKENING) AWAKENING_HEALTH else 1f
            val scale = (if (kind.boss) gate.rank.bossHealth else gate.rank.foeHealth) * difficulty * awakening * floorScale(room)
            val hp = (kind.health * scale * (if (elite) 1.3f else 1f)).roundToInt()
            if (kind == FoeKind.SWARM) {
                // A pack rises around the spawn point.
                repeat(Foe.SWARM_PACK) { i ->
                    val a = i * 2.1f
                    val (x, y) = Movement.move(walkable, p.x + 0.5f, p.y + 0.5f, cos(a) * 0.7f, sin(a) * 0.7f, kind.radius)
                    foes += Foe(nextFoeId++, kind, x, y, hp, elite)
                }
            } else {
                foes += Foe(nextFoeId++, kind, p.x + 0.5f, p.y + 0.5f, hp, elite)
            }
        }
        val brutes = FoeKind.BRUTE in threats
        when (room.role) {
            RoomRole.FIGHT -> {
                // The first fight is gentler: 3 enemies, then 4, and 5 from C rank. At most one Brute.
                val base = if (room.index <= 1) 3 else 4
                val count = min(points.size, base + if (gate.rank >= GateRank.C && room.index > 1) 1 else 0)
                val bruteAt = if (brutes && rng.nextFloat() < 0.6f) rng.nextInt(count) else -1
                points.take(count).forEachIndexed { i, p -> add(if (i == bruteAt) FoeKind.BRUTE else other(), p) }
            }
            RoomRole.ELITE -> {
                // Two elite Brutes from D rank up; E keeps one so a new hunter's low STR isn't a wall.
                // Without Brutes in the mix, the room's heavy hitters are elites of the gate's other families.
                val count = min(points.size, 4)
                val heavy = if (gate.rank == GateRank.E) 1 else 2
                points.take(count).forEachIndexed { i, p ->
                    add(if (i < heavy && brutes) FoeKind.BRUTE else other(), p, elite = true)
                }
            }
            RoomRole.BOSS -> add(if (gate.format == GateFormat.HUNT) FoeKind.BEHEMOTH else FoeKind.WARDEN, points.first())
            else -> Unit
        }
    }

    private fun updateFoe(f: Foe, realDt: Float) {
        f.flash -= realDt
        f.slowed -= realDt
        f.marked -= realDt
        // Stillness: half speed for movement and wind-ups alike.
        val dt = if (f.slowed > 0f) realDt * Moves.STILLNESS_SCALE else realDt
        val h = hunter
        val dx = h.x - f.x
        val dy = h.y - f.y
        val d = hypot(dx, dy).takeIf { it > 0f } ?: 1f
        f.timer -= dt
        if (f.state == FoeState.SPAWNING) {
            if (f.timer <= 0f) f.state = FoeState.MOVE
            return
        }
        val dmg = gate.rank.foeDamage * difficulty * (if (gate.format == GateFormat.AWAKENING) AWAKENING_HEALTH else 1f) *
            (activeRoom?.let { floorScale(it) } ?: 1f)
        when (f.kind) {
            FoeKind.SKIRMISHER -> when (f.state) {
                FoeState.MOVE ->
                    if (d > Foe.SK_LUNGE_RANGE || !pathing.clearLine(f.x, f.y, h.x, h.y, f.radius)) walk(f, dt)
                    else {
                        f.windUp(FoeAttack.LUNGE, Foe.SK_WIND)
                        f.aimX = dx / d
                        f.aimY = dy / d
                    }
                FoeState.WIND -> if (f.timer <= 0f) {
                    f.state = FoeState.LUNGE
                    f.timer = Foe.SK_LUNGE_TIME
                    f.hitDone = false
                }
                FoeState.LUNGE -> {
                    dash(f, f.aimX * Foe.SK_LUNGE_SPEED * dt, f.aimY * Foe.SK_LUNGE_SPEED * dt)
                    if (!f.hitDone && dist(f.x, f.y, h.x, h.y) < f.radius + Moves.HUNTER_RADIUS + 0.07f) {
                        f.hitDone = true
                        hurtHunter((Foe.SK_DAMAGE * dmg).roundToInt())
                    }
                    if (f.timer <= 0f) {
                        f.state = FoeState.RECOVER
                        f.timer = Foe.SK_RECOVER
                    }
                }
                FoeState.RECOVER -> if (f.timer <= 0f) f.state = FoeState.MOVE
                else -> f.state = FoeState.MOVE
            }
            FoeKind.BRUTE -> when (f.state) {
                FoeState.MOVE ->
                    if (d > Foe.BRUTE_RANGE) walk(f, dt) else f.windUp(FoeAttack.SLAM, Foe.BRUTE_WIND)
                FoeState.WIND -> if (f.timer <= 0f) {
                    events += CombatEvent.Ring(f.x, f.y, Foe.BRUTE_SLAM_RADIUS, danger = true)
                    if (dist(f.x, f.y, h.x, h.y) < Foe.BRUTE_SLAM_RADIUS + Moves.HUNTER_RADIUS) {
                        hurtHunter((Foe.BRUTE_DAMAGE * dmg * (if (f.elite) 1.15f else 1f)).roundToInt())
                    }
                    f.state = FoeState.RECOVER
                    f.timer = Foe.BRUTE_RECOVER
                }
                FoeState.RECOVER -> if (f.timer <= 0f) f.state = FoeState.MOVE
                else -> f.state = FoeState.MOVE
            }
            FoeKind.SWARM -> when (f.state) {
                FoeState.MOVE ->
                    if (d > f.radius + Moves.HUNTER_RADIUS + Foe.SWARM_REACH) walk(f, dt) else f.windUp(FoeAttack.BITE, Foe.SWARM_WIND)
                FoeState.WIND -> if (f.timer <= 0f) {
                    if (d < f.radius + Moves.HUNTER_RADIUS + Foe.SWARM_REACH + 0.25f) {
                        hurtHunter((Foe.SWARM_DAMAGE * dmg * (if (f.elite) 1.15f else 1f)).roundToInt())
                    }
                    f.state = FoeState.RECOVER
                    f.timer = Foe.SWARM_RECOVER
                }
                FoeState.RECOVER -> if (f.timer <= 0f) f.state = FoeState.MOVE
                else -> f.state = FoeState.MOVE
            }
            FoeKind.CASTER -> when (f.state) {
                FoeState.MOVE -> {
                    val sees = pathing.clearLine(f.x, f.y, h.x, h.y, 0.1f)
                    when {
                        d > Foe.CASTER_FAR || !sees -> walk(f, dt)
                        d < Foe.CASTER_NEAR -> {
                            // Back away from the hunter.
                            val step = f.kind.speed * dt
                            val (nx, ny) = Movement.move(walkable, f.x, f.y, -dx / d * step, -dy / d * step, f.radius)
                            if (nx == f.x && ny == f.y) castAt(f, h) else {
                                f.x = nx
                                f.y = ny
                            }
                        }
                        else -> castAt(f, h)
                    }
                }
                FoeState.WIND -> if (f.timer <= 0f) {
                    events += CombatEvent.Ring(f.aimX, f.aimY, Foe.CASTER_RADIUS, danger = true)
                    if (dist(f.aimX, f.aimY, h.x, h.y) < Foe.CASTER_RADIUS + Moves.HUNTER_RADIUS) {
                        hurtHunter((Foe.CASTER_DAMAGE * dmg * (if (f.elite) 1.15f else 1f)).roundToInt())
                    }
                    f.state = FoeState.RECOVER
                    f.timer = Foe.CASTER_RECOVER
                }
                FoeState.RECOVER -> if (f.timer <= 0f) f.state = FoeState.MOVE
                else -> f.state = FoeState.MOVE
            }
            FoeKind.WARDEN, FoeKind.BEHEMOTH -> updateWarden(f, dt, dx, dy, d, dmg)
        }
    }

    private fun updateWarden(f: Foe, dt: Float, dx: Float, dy: Float, d: Float, dmg: Float) {
        val h = hunter
        // The Warden calls two Skirmishers at half health; the Behemoth calls its pack at 2/3 and 1/3.
        val behemoth = f.kind == FoeKind.BEHEMOTH
        val thresholds = if (behemoth) listOf(2f / 3f, 1f / 3f) else listOf(0.5f)
        if (aidCalls < thresholds.size && f.hp < f.maxHp * thresholds[aidCalls]) {
            aidCalls++
            val kind = if (behemoth) other() else FoeKind.SKIRMISHER
            val fallback = activeRoom?.spawns?.filter { dist(it.x + 0.5f, it.y + 0.5f, f.x, f.y) > 0.1f }
                .orEmpty()
                .ifEmpty { listOf(Point(f.x.toInt() + 2, f.y.toInt()), Point(f.x.toInt() - 2, f.y.toInt())) }
                .first()
            val hp = (kind.health * gate.rank.foeHealth * difficulty).roundToInt()
            listOf(-2.5f, 2.5f).forEach { ox ->
                val sx = f.x + ox
                val (px, py) = if (!Movement.blocked(walkable, sx, f.y, kind.radius)) sx to f.y else fallback.x + 0.5f to fallback.y + 0.5f
                if (kind == FoeKind.SWARM) {
                    repeat(Foe.SWARM_PACK) { i -> foes += Foe(nextFoeId++, kind, px + (i - 1) * 0.3f, py, hp, elite = false) }
                } else {
                    foes += Foe(nextFoeId++, kind, px, py, hp, elite = false)
                }
            }
            val name = if (behemoth) "THE BEHEMOTH" else "THE WARDEN"
            events += CombatEvent.Text(f.x, f.y + f.radius + 1f, "$name CALLS FOR AID", important = true)
        }
        when (f.state) {
            FoeState.MOVE -> {
                if (d > Foe.WARDEN_KEEP) walk(f, dt)
                f.cooldown -= dt
                if (f.cooldown <= 0f) {
                    if (f.nextAttack == FoeAttack.SLAM && d < Foe.WARDEN_SLAM_RANGE) {
                        f.windUp(FoeAttack.SLAM, Foe.WARDEN_SLAM_WIND)
                        f.nextAttack = FoeAttack.CHARGE
                    } else if (f.nextAttack == FoeAttack.CHARGE) {
                        f.windUp(FoeAttack.CHARGE, Foe.WARDEN_CHARGE_WIND)
                        f.aimX = dx / d
                        f.aimY = dy / d
                        f.nextAttack = FoeAttack.SLAM
                    } else {
                        f.cooldown = 0.3f
                    }
                }
            }
            FoeState.WIND -> if (f.timer <= 0f) {
                if (f.attack == FoeAttack.SLAM) {
                    events += CombatEvent.Ring(f.x, f.y, f.slamRadius, danger = true)
                    if (dist(f.x, f.y, h.x, h.y) < f.slamRadius + Moves.HUNTER_RADIUS) {
                        hurtHunter(((if (behemoth) Foe.BEHEMOTH_SLAM_DAMAGE else Foe.WARDEN_SLAM_DAMAGE) * dmg).roundToInt())
                    }
                    f.state = FoeState.RECOVER
                    f.timer = Foe.WARDEN_RECOVER_SLAM
                } else {
                    f.state = FoeState.CHARGE
                    f.timer = Foe.WARDEN_CHARGE_TIME
                    f.hitDone = false
                }
            }
            FoeState.CHARGE -> {
                dash(f, f.aimX * Foe.WARDEN_CHARGE_SPEED * dt, f.aimY * Foe.WARDEN_CHARGE_SPEED * dt)
                if (!f.hitDone && dist(f.x, f.y, h.x, h.y) < f.radius + Moves.HUNTER_RADIUS) {
                    f.hitDone = true
                    hurtHunter((Foe.WARDEN_CHARGE_DAMAGE * dmg).roundToInt())
                }
                if (f.timer <= 0f) {
                    f.state = FoeState.RECOVER
                    f.timer = Foe.WARDEN_RECOVER_CHARGE
                }
            }
            FoeState.RECOVER -> if (f.timer <= 0f) {
                f.state = FoeState.MOVE
                f.cooldown = 1f
            }
            else -> f.state = FoeState.MOVE
        }
    }

    /** A Caster marks where the hunter stands. SENSE stretches the warning (derived.tellTime). */
    private fun castAt(f: Foe, h: Hunter) {
        f.windUp(FoeAttack.CAST, Foe.CASTER_WIND * derived.tellTime)
        f.aimX = h.x
        f.aimY = h.y
    }

    /** Walk toward the hunter: straight when the way is clear, else along a gdx-ai A* path. */
    private fun walk(f: Foe, dt: Float) {
        val h = hunter
        f.repathIn -= dt
        val direct = pathing.clearLine(f.x, f.y, h.x, h.y, f.radius)
        val (tx, ty) = if (direct) {
            f.waypoint = null
            h.x to h.y
        } else {
            if (f.waypoint == null || f.repathIn <= 0f) {
                f.waypoint = pathing.nextWaypoint(f.x, f.y, h.x, h.y, f.radius)
                f.repathIn = REPATH
            }
            f.waypoint ?: return
        }
        val dx = tx - f.x
        val dy = ty - f.y
        val d = hypot(dx, dy)
        if (d < 0.05f) {
            f.waypoint = null
            return
        }
        val step = min(d, f.kind.speed * dt)
        val (nx, ny) = Movement.move(walkable, f.x, f.y, dx / d * step, dy / d * step, f.radius)
        f.x = nx
        f.y = ny
    }

    private fun dash(f: Foe, dx: Float, dy: Float) {
        val steps = max(1, (hypot(dx, dy) / 0.3f).toInt() + 1)
        repeat(steps) {
            val (nx, ny) = Movement.move(walkable, f.x, f.y, dx / steps, dy / steps, f.radius)
            f.x = nx
            f.y = ny
        }
    }

    /** Gentle push apart so a pack doesn't stack into one blob (gdx-ai's separation idea, in one pass). */
    private fun separateFoes() {
        for (i in foes.indices) for (j in i + 1 until foes.size) {
            val a = foes[i]
            val b = foes[j]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val d = hypot(dx, dy)
            val overlap = a.radius + b.radius - d
            if (overlap <= 0f || d == 0f) continue
            val push = overlap / 2f
            val ux = dx / d
            val uy = dy / d
            Movement.move(walkable, a.x, a.y, -ux * push, -uy * push, a.radius).let { a.x = it.first; a.y = it.second }
            Movement.move(walkable, b.x, b.y, ux * push, uy * push, b.radius).let { b.x = it.first; b.y = it.second }
        }
    }

    private fun hit(f: Foe, amount: Float, canCrit: Boolean, extraCrit: Float = 0f) {
        val crit = canCrit && rng.nextFloat() < derived.critChance + extraCrit
        val mark = if (f.marked > 0f) Moves.MARK_MULTIPLIER else 1f
        val dmg = (amount * mark * (if (crit) 2f else 1f) * (if (f.kind.armored) derived.armorBreak else 1f)).roundToInt()
        f.hp -= dmg
        f.flash = FLASH_TIME
        damageDealt += dmg
        events += CombatEvent.Damage(f.x, f.y + f.radius + 0.3f, dmg, crit)
    }

    private fun hurtHunter(amount: Int) {
        val h = hunter
        if (h.invulnerable > 0f) {
            if (time - h.invulnerableSince < Moves.PERFECT_WINDOW && slowMotion <= 0f) {
                slowMotion = Moves.SLOW_MO_TIME
                perfectDodges++
                h.energy = min(Moves.MAX_ENERGY, h.energy + Moves.PERFECT_ENERGY)
                events += CombatEvent.PerfectDodge
                events += CombatEvent.Text(h.x, h.y + 1.1f, "PERFECT DODGE")
            }
            return
        }
        val taken = if (h.ironSkin > 0f) (amount * Moves.IRON_SKIN_SHARE).roundToInt() else amount
        h.hp -= taken
        damageTaken += taken
        h.hurtFlash = 0.2f
        events += CombatEvent.HunterHurt(taken)
        events += CombatEvent.Damage(h.x, h.y + 0.9f, -taken, crit = false)
    }

    fun nearestFoe(): Foe? = foes.filter { it.alive && it.state != FoeState.SPAWNING }
        .minByOrNull { dist(it.x, it.y, hunter.x, hunter.y) }

    fun roomOfHunter(): Room? = gate.roomAt(Point(floor(hunter.x).toInt(), floor(hunter.y).toInt()))

    companion object {
        /** How long an enemy flashes white when hit. */
        const val FLASH_TIME = 0.08f

        /** The Awakening's enemies have half health and hit half as hard: it's a tutorial. */
        const val AWAKENING_HEALTH = 0.5f

        /** The Awakening's hints, one per room after the entrance. */
        val TUTORIAL = listOf(
            "YOU ATTACK ON YOUR OWN. MOVE WITH YOUR LEFT THUMB",
            "RED MEANS AN ATTACK IS COMING. DODGE THROUGH IT",
            "SKILLS COST ENERGY. USE THEM ON THE WARDEN",
        )

        /** The M2 mix, for runs started without a board gate. */
        val DEFAULT_THREATS = listOf(FoeKind.SKIRMISHER, FoeKind.BRUTE)
        private val FIGHT_ROLES = setOf(RoomRole.FIGHT, RoomRole.ELITE, RoomRole.BOSS)
        private const val REPATH = 0.4f

        private fun dist(ax: Float, ay: Float, bx: Float, by: Float) = hypot(ax - bx, ay - by)

        /** Distance from (px, py) to the segment from (ax, ay) to (bx, by). */
        internal fun segmentDistance(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
            val vx = bx - ax
            val vy = by - ay
            val len2 = vx * vx + vy * vy
            val t = if (len2 == 0f) 0f else (((px - ax) * vx + (py - ay) * vy) / len2).coerceIn(0f, 1f)
            return dist(px, py, ax + t * vx, ay + t * vy)
        }
    }
}
