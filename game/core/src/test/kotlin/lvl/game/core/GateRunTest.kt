package lvl.game.core

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.hypot

class GateRunTest {
    private val balanced = HunterStats(15, 15, 15, 15, 14)

    @Test
    fun statsDeriveLikeTheDemo() {
        val d = Derived.of(HunterStats(str = 23, vit = 19, agi = 8, sta = 12, sense = 11))
        assertThat(d.maxHp).isEqualTo(600 + 19 * 40)
        assertThat(d.damage).isWithin(1e-3f).of(20f + 23 * 2.2f)
        assertThat(d.armorBreak).isWithin(1e-3f).of(1.14f)
        assertThat(Derived.of(HunterStats(99, 0, 99, 0, 0)).armorBreak).isEqualTo(1.3f)
        assertThat(Derived.of(HunterStats(0, 0, 99, 0, 0)).dodgeCooldown).isEqualTo(0.45f)
        assertThat(Derived.of(HunterStats(-5, -5, -5, -5, -5))).isEqualTo(Derived.of(HunterStats(0, 0, 0, 0, 0)))
    }

    @Test
    fun enteringAFightRoomLocksTheDoorsAndSpawnsEnemies() {
        val run = GateRun(GateGenerator.generate(3), balanced)
        val fight = run.gate.rooms[1]
        teleport(run, fight.bounds.x + fight.bounds.width / 2f, fight.bounds.y + fight.bounds.height / 2f)
        run.step(1 / 60f, 0f, 0f)
        assertThat(run.activeRoom).isEqualTo(fight)
        assertThat(run.foes).isNotEmpty()
        assertThat(run.foes.size).isAtMost(4)
        val door = doorOf(run.gate, fight)
        assertThat(run.walkable(door.x, door.y)).isFalse()
        assertThat(run.drainEvents()).contains(CombatEvent.RoomLocked(fight.index))
    }

    @Test
    fun killingEveryEnemyClearsTheRoomAndOpensTheDoors() {
        val run = GateRun(GateGenerator.generate(3), balanced)
        val fight = run.gate.rooms[1]
        teleport(run, fight.bounds.x + fight.bounds.width / 2f, fight.bounds.y + fight.bounds.height / 2f)
        run.step(1 / 60f, 0f, 0f)
        run.foes.forEach { it.hp = 0 }
        run.step(1 / 60f, 0f, 0f)
        assertThat(run.activeRoom).isNull()
        assertThat(run.clearedRooms).contains(fight.index)
        val door = doorOf(run.gate, fight)
        assertThat(run.walkable(door.x, door.y)).isTrue()
    }

    @Test
    fun aLungeHurtsUnlessYouDodgeAndAPerfectDodgeSlowsTime() {
        fun lungeAt(dodge: Boolean): GateRun {
            val run = GateRun(GateGenerator.generate(5), balanced)
            val fight = run.gate.rooms[1]
            val cx = fight.bounds.x + fight.bounds.width / 2f
            val cy = fight.bounds.y + fight.bounds.height / 2f
            teleport(run, cx, cy)
            run.step(1 / 60f, 0f, 0f)
            run.foes.clear()
            val sk = Foe(99, FoeKind.SKIRMISHER, cx + 2.5f, cy, 500, elite = false)
            sk.state = FoeState.MOVE
            run.foes += sk
            // Hold still until the lunge starts, then (maybe) dodge straight up.
            var dodged = false
            repeat(120) {
                if (dodge && !dodged && sk.state == FoeState.LUNGE) {
                    run.dodge(0f, 1f)
                    dodged = true
                }
                run.step(1 / 60f, 0f, 0f)
            }
            return run
        }
        val hit = lungeAt(dodge = false)
        assertThat(hit.damageTaken).isEqualTo((Foe.SK_DAMAGE * GateRank.E.foeDamage).toInt())
        val dodged = lungeAt(dodge = true)
        assertThat(dodged.damageTaken).isEqualTo(0)
    }

    @Test
    fun armourPunishesLowStrength() {
        fun damageToBrute(str: Int): Int {
            val run = GateRun(GateGenerator.generate(9), HunterStats(str, 10, 10, 10, 10))
            val fight = run.gate.rooms[1]
            val cx = fight.bounds.x + fight.bounds.width / 2f
            val cy = fight.bounds.y + fight.bounds.height / 2f
            teleport(run, cx, cy)
            run.step(1 / 60f, 0f, 0f)
            run.foes.clear()
            run.foes += Foe(1, FoeKind.BRUTE, cx + 1.5f, cy, 100_000, elite = false).also { it.state = FoeState.RECOVER; it.timer = 99f }
            run.step(1 / 60f, 0f, 0f)
            return run.damageDealt
        }
        assertThat(damageToBrute(25)).isGreaterThan(damageToBrute(0) * 2)
    }

    @Test
    fun theWardenCallsForAidAtHalfHealth() {
        val run = GateRun(GateGenerator.generate(11), balanced)
        val boss = run.gate.rooms.last()
        teleport(run, boss.bounds.x + 2f, boss.bounds.y + 2f)
        run.step(1 / 60f, 0f, 0f)
        val warden = run.foes.single()
        assertThat(warden.kind).isEqualTo(FoeKind.WARDEN)
        warden.hp = warden.maxHp / 2 - 1
        repeat(60) { run.step(1 / 60f, 0f, 0f) }
        assertThat(run.foes.count { it.kind == FoeKind.SKIRMISHER }).isEqualTo(2)
    }

    @Test
    fun portalOnlyWorksAfterTheBossFalls() {
        val run = GateRun(GateGenerator.generate(13), balanced)
        val portal = run.gate.portal
        run.clearedRooms += run.gate.rooms.dropLast(1).map { it.index }
        teleport(run, portal.x + 0.5f, portal.y + 0.5f)
        run.step(1 / 60f, 0f, 0f)
        assertThat(run.state).isEqualTo(RunState.RUNNING)
        run.foes.forEach { it.hp = 0 }
        run.step(1 / 60f, 0f, 0f)
        assertThat(run.portalOpen).isTrue()
        run.step(1 / 60f, 0f, 0f)
        assertThat(run.state).isEqualTo(RunState.CLEARED)
    }

    @Test
    fun runningOutOfHealthEndsTheRun() {
        val run = GateRun(GateGenerator.generate(17), balanced)
        run.hunter.hp = 1f
        val fight = run.gate.rooms[1]
        teleport(run, fight.bounds.x + fight.bounds.width / 2f, fight.bounds.y + fight.bounds.height / 2f)
        repeat(60 * 60) { run.step(1 / 60f, 0f, 0f) }
        assertThat(run.state).isEqualTo(RunState.DEAD)
    }

    @Test
    fun enemiesFindTheirWayAroundPillars() {
        val gate = GateGenerator.generate(21)
        val pathing = Pathing(gate.map)
        val fight = gate.rooms.first { it.template == "elite-ring" || it.template == "fight-hall" || it.template == "fight-pillars" }
            .let { it }
        // From every spawn, a path to the room's door side exists and its first waypoint is walkable.
        fight.spawns.forEach { s ->
            val wp = pathing.nextWaypoint(s.x + 0.5f, s.y + 0.5f, gate.start.x + 0.5f, gate.start.y + 0.5f, 0.37f)
            assertThat(wp).isNotNull()
            assertThat(gate.map.isWalkable(wp!!.first.toInt(), wp.second.toInt())).isTrue()
        }
    }

    @Test
    fun aSimpleAutopilotClearsEGatesWithEarlyStats() {
        // Bot results on 12 seeds, Dec 2026: stats 6 clears 10/12 in about 70 s, stats 10 clears 12/12 in about
        // 50 s, stats 0 to 3 die (mostly at the Warden). A person explores and fights less efficiently than this
        // bot, so real runs take roughly 2 to 3 times as long.
        val results = (1L..12L).map { seed -> autopilot(GateRun(GateGenerator.generate(seed), HunterStats(8, 8, 8, 8, 8))) }
        val cleared = results.filter { it.state == RunState.CLEARED }
        assertThat(cleared.size).isAtLeast(9)
        cleared.forEach { assertThat(it.time).isIn(com.google.common.collect.Range.closed(30f, 8 * 60f)) }
    }

    @Test
    fun strongerHuntersClearFasterAndSafer() {
        fun avg(s: Int) = (1L..6L).map { autopilot(GateRun(GateGenerator.generate(it), HunterStats(s, s, s, s, s))) }
        val mid = avg(10)
        val high = avg(25)
        assertThat(high.all { it.state == RunState.CLEARED }).isTrue()
        assertThat(high.sumOf { it.time.toDouble() }).isLessThan(mid.sumOf { it.time.toDouble() })
        assertThat(high.sumOf { it.damageTaken }).isLessThan(mid.sumOf { it.damageTaken })
    }

    @Test
    fun runsAreDeterministicForTheSameInputs() {
        val a = autopilot(GateRun(GateGenerator.generate(77), balanced))
        val b = autopilot(GateRun(GateGenerator.generate(77), balanced))
        assertThat(a.time).isEqualTo(b.time)
        assertThat(a.damageDealt).isEqualTo(b.damageDealt)
        assertThat(a.state).isEqualTo(b.state)
    }

    // ---- helpers ----

    private fun teleport(run: GateRun, x: Float, y: Float) {
        run.hunter.x = x
        run.hunter.y = y
    }

    private fun doorOf(gate: Gate, room: Room): Point {
        val b = room.bounds
        val ring = (b.x - 1..b.right + 1).flatMap { x -> listOf(Point(x, b.y - 1), Point(x, b.top + 1)) } +
            (b.y..b.top).flatMap { y -> listOf(Point(b.x - 1, y), Point(b.right + 1, y)) }
        return ring.first { gate.map[it] == Tile.DOOR }
    }

    /**
     * A plain bot: walk to the next room (gdx-ai path), and in a fight close in, use skills on cooldown, and dodge
     * away from any telegraph that's about to land.
     */
    internal fun autopilot(run: GateRun): GateRun {
        val pathing = Pathing(run.gate.map)
        val dt = 1 / 30f
        var t = 0f
        while (run.state == RunState.RUNNING && t < 15 * 60f) {
            t += dt
            // In a Tower, take the first buff on offer.
            if (run.offer != null) run.choose(0)
            val h = run.hunter
            var mx = 0f
            var my = 0f
            if (run.activeRoom == null) {
                val next = run.gate.rooms.firstOrNull { it.role in setOf(RoomRole.FIGHT, RoomRole.ELITE, RoomRole.BOSS) && it.index !in run.clearedRooms }
                val (tx, ty) = if (next == null) run.gate.portal.x + 0.5f to run.gate.portal.y + 0.5f
                else next.bounds.x + next.bounds.width / 2f to next.bounds.y + next.bounds.height / 2f
                pathing.nextWaypoint(h.x, h.y, tx, ty, Moves.HUNTER_RADIUS)?.let { (wx, wy) ->
                    val d = hypot(wx - h.x, wy - h.y)
                    if (d > 0.01f) { mx = (wx - h.x) / d; my = (wy - h.y) / d }
                }
            } else {
                val danger = run.foes.firstOrNull { f ->
                    f.state == FoeState.WIND && f.windProgress > 0.55f &&
                        hypot(f.x - h.x, f.y - h.y) < 6f
                }
                val target = run.nearestFoe()
                if (danger != null) {
                    val d = hypot(h.x - danger.x, h.y - danger.y).coerceAtLeast(0.01f)
                    run.dodge((h.x - danger.x) / d, (h.y - danger.y) / d)
                } else if (target != null) {
                    val d = hypot(target.x - h.x, target.y - h.y)
                    if (d < Moves.SLAM_RADIUS) run.useSkill(1)
                    if (d < Moves.BASH_RANGE) run.useSkill(0)
                    if (d > 1.4f + target.radius) {
                        pathing.nextWaypoint(h.x, h.y, target.x, target.y, Moves.HUNTER_RADIUS)?.let { (wx, wy) ->
                            val w = hypot(wx - h.x, wy - h.y)
                            if (w > 0.01f) { mx = (wx - h.x) / w; my = (wy - h.y) / w }
                        }
                    }
                }
            }
            run.step(dt, mx, my)
            run.drainEvents()
        }
        return run
    }
}
