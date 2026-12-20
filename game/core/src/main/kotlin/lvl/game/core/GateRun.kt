package lvl.game.core

import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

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
    var bashIn = 0f
    var slamIn = 0f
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
class GateRun(val gate: Gate, stats: HunterStats) {
    val derived = Derived.of(stats)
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
    private var bossCalledForAid = false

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

    /** Shield Bash: a cone in front, staggers an enemy mid wind-up. */
    fun bash() {
        val h = hunter
        if (state != RunState.RUNNING || h.bashIn > 0f || h.energy < Moves.BASH_COST) return
        h.energy -= Moves.BASH_COST
        h.bashIn = Moves.BASH_COOLDOWN
        events += CombatEvent.Cone(h.x, h.y, atan2(h.faceY, h.faceX))
        for (f in foes.toList()) {
            if (!f.alive || f.state == FoeState.SPAWNING) continue
            val dx = f.x - h.x
            val dy = f.y - h.y
            val d = hypot(dx, dy)
            if (d > Moves.BASH_RANGE + f.radius) continue
            val angle = acos(((dx * h.faceX + dy * h.faceY) / (if (d > 0f) d else 1f)).coerceIn(-1f, 1f))
            if (angle > Moves.BASH_HALF_ANGLE) continue
            hit(f, derived.damage * Moves.BASH_MULTIPLIER * derived.skillPower, canCrit = true)
            if (!f.kind.boss && f.state == FoeState.WIND) {
                f.state = FoeState.RECOVER
                f.timer = Moves.BASH_STAGGER
                events += CombatEvent.Text(f.x, f.y + f.radius + 0.6f, "STAGGER")
            }
        }
    }

    /** Ground Slam: big ring around you. */
    fun slam() {
        val h = hunter
        if (state != RunState.RUNNING || h.slamIn > 0f || h.energy < Moves.SLAM_COST) return
        h.energy -= Moves.SLAM_COST
        h.slamIn = Moves.SLAM_COOLDOWN
        events += CombatEvent.Ring(h.x, h.y, Moves.SLAM_RADIUS, danger = false)
        for (f in foes.toList()) {
            if (!f.alive || f.state == FoeState.SPAWNING) continue
            if (dist(f.x, f.y, h.x, h.y) < Moves.SLAM_RADIUS + f.radius) {
                hit(f, derived.damage * Moves.SLAM_MULTIPLIER * derived.skillPower, canCrit = true)
            }
        }
    }

    // ---- simulation ----

    /** Advance by [realDt] seconds of wall time with the stick at (moveX, moveY), each in -1..1. */
    fun step(realDt: Float, moveX: Float, moveY: Float) {
        if (state != RunState.RUNNING) return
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
        h.bashIn -= dt
        h.slamIn -= dt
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
        foes.removeAll(dead.toSet())

        activeRoom?.let { room ->
            if (foes.isEmpty()) {
                clearedRooms += room.index
                activeRoom = null
                events += CombatEvent.RoomCleared(room.index)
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
    }

    private fun spawnFor(room: Room) {
        val points = room.spawns.shuffled(rng)
        fun add(kind: FoeKind, p: Point, elite: Boolean = false) {
            val scale = if (kind.boss) gate.rank.bossHealth else gate.rank.foeHealth
            val hp = (kind.health * scale * (if (elite) 1.3f else 1f)).roundToInt()
            foes += Foe(nextFoeId++, kind, p.x + 0.5f, p.y + 0.5f, hp, elite)
        }
        when (room.role) {
            RoomRole.FIGHT -> {
                // The first fight is gentler: 3 enemies, then 4. At most one Brute.
                val count = min(points.size, if (room.index <= 1) 3 else 4)
                val bruteAt = if (rng.nextFloat() < 0.6f) rng.nextInt(count) else -1
                points.take(count).forEachIndexed { i, p -> add(if (i == bruteAt) FoeKind.BRUTE else FoeKind.SKIRMISHER, p) }
            }
            RoomRole.ELITE -> {
                // Two elite Brutes from D rank up; E keeps one so a new hunter's low STR isn't a wall.
                val count = min(points.size, 4)
                val brutes = if (gate.rank == GateRank.E) 1 else 2
                points.take(count).forEachIndexed { i, p -> add(if (i < brutes) FoeKind.BRUTE else FoeKind.SKIRMISHER, p, elite = true) }
            }
            RoomRole.BOSS -> add(FoeKind.WARDEN, points.first())
            else -> Unit
        }
    }

    private fun updateFoe(f: Foe, dt: Float) {
        val h = hunter
        val dx = h.x - f.x
        val dy = h.y - f.y
        val d = hypot(dx, dy).takeIf { it > 0f } ?: 1f
        f.timer -= dt
        if (f.state == FoeState.SPAWNING) {
            if (f.timer <= 0f) f.state = FoeState.MOVE
            return
        }
        val dmg = gate.rank.foeDamage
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
            FoeKind.WARDEN -> updateWarden(f, dt, dx, dy, d, dmg)
        }
    }

    private fun updateWarden(f: Foe, dt: Float, dx: Float, dy: Float, d: Float, dmg: Float) {
        val h = hunter
        if (!bossCalledForAid && f.hp < f.maxHp / 2) {
            bossCalledForAid = true
            activeRoom?.spawns?.filter { dist(it.x + 0.5f, it.y + 0.5f, f.x, f.y) > 0.1f }
                .orEmpty()
                .ifEmpty { listOf(Point(f.x.toInt() + 2, f.y.toInt()), Point(f.x.toInt() - 2, f.y.toInt())) }
                .let { pts ->
                    val hp = (FoeKind.SKIRMISHER.health * gate.rank.foeHealth).roundToInt()
                    // Two Skirmishers rise beside the Warden.
                    listOf(-2.5f, 2.5f).forEach { ox ->
                        val sx = f.x + ox
                        val (px, py) = if (!Movement.blocked(walkable, sx, f.y, FoeKind.SKIRMISHER.radius)) sx to f.y
                        else pts.first().let { it.x + 0.5f to it.y + 0.5f }
                        foes += Foe(nextFoeId++, FoeKind.SKIRMISHER, px, py, hp, elite = false)
                    }
                }
            events += CombatEvent.Text(f.x, f.y + f.radius + 1f, "THE WARDEN CALLS FOR AID", important = true)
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
                    events += CombatEvent.Ring(f.x, f.y, Foe.WARDEN_SLAM_RADIUS, danger = true)
                    if (dist(f.x, f.y, h.x, h.y) < Foe.WARDEN_SLAM_RADIUS + Moves.HUNTER_RADIUS) {
                        hurtHunter((Foe.WARDEN_SLAM_DAMAGE * dmg).roundToInt())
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

    private fun hit(f: Foe, amount: Float, canCrit: Boolean) {
        val crit = canCrit && rng.nextFloat() < derived.critChance
        val dmg = (amount * (if (crit) 2f else 1f) * (if (f.kind.armored) derived.armorBreak else 1f)).roundToInt()
        f.hp -= dmg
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
        h.hp -= amount
        damageTaken += amount
        h.hurtFlash = 0.2f
        events += CombatEvent.HunterHurt(amount)
        events += CombatEvent.Damage(h.x, h.y + 0.9f, -amount, crit = false)
    }

    fun nearestFoe(): Foe? = foes.filter { it.alive && it.state != FoeState.SPAWNING }
        .minByOrNull { dist(it.x, it.y, hunter.x, hunter.y) }

    fun roomOfHunter(): Room? = gate.roomAt(Point(floor(hunter.x).toInt(), floor(hunter.y).toInt()))

    companion object {
        private val FIGHT_ROLES = setOf(RoomRole.FIGHT, RoomRole.ELITE, RoomRole.BOSS)
        private const val REPATH = 0.4f

        private fun dist(ax: Float, ay: Float, bx: Float, by: Float) = hypot(ax - bx, ay - by)
    }
}
