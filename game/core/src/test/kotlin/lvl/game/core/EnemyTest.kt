package lvl.game.core

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

class EnemyTest {
    /** A run standing still in a cleared-out fight room with one enemy [dx] tiles to the right. */
    private fun arena(kind: FoeKind, dx: Float, stats: HunterStats = HunterStats(10, 10, 10, 10, 10)): Pair<GateRun, Foe> {
        val run = GateRun(GateGenerator.generate(5), stats)
        val fight = run.gate.rooms[1]
        val cx = fight.bounds.x + fight.bounds.width / 2f
        val cy = fight.bounds.y + fight.bounds.height / 2f
        run.hunter.x = cx
        run.hunter.y = cy
        run.step(1 / 60f, 0f, 0f)
        run.foes.clear()
        val foe = Foe(99, kind, cx + dx, cy, 100_000, elite = false).apply { state = FoeState.MOVE; timer = 0f }
        run.foes += foe
        run.drainEvents()
        return run to foe
    }

    private fun GateRun.wait(seconds: Float) = repeat((seconds * 60).toInt()) { step(1 / 60f, 0f, 0f) }

    @Test
    fun swarmlingsCloseInAndBite() {
        val (run, foe) = arena(FoeKind.SWARM, dx = 3f)
        val full = run.hunter.hp
        run.wait(2f)
        assertThat(foe.x).isLessThan(run.hunter.x + 1f)
        assertThat(run.hunter.hp).isLessThan(full)
    }

    @Test
    fun aCasterDropsABlastWhereYouStoodAndYouCanStepOut() {
        fun blast(dodge: Boolean): Float {
            val (run, foe) = arena(FoeKind.CASTER, dx = 5f)
            val full = run.hunter.hp
            run.step(1 / 60f, 0f, 0f)
            assertThat(foe.attack).isEqualTo(FoeAttack.CAST)
            assertThat(foe.aimX).isWithin(0.2f).of(run.hunter.x)
            // Walk up out of the marked circle before it lands.
            repeat(80) { run.step(1 / 60f, 0f, if (dodge) 1f else 0f) }
            return full - run.hunter.hp
        }
        assertThat(blast(dodge = false)).isGreaterThan(0f)
        assertThat(blast(dodge = true)).isEqualTo(0f)
    }

    @Test
    fun aCasterBacksAwayWhenYouGetClose() {
        val (run, foe) = arena(FoeKind.CASTER, dx = 2f)
        val start = foe.x
        run.wait(0.3f)
        assertThat(foe.x).isGreaterThan(start)
    }

    @Test
    fun senseGivesYouLongerToReadACasterBlast() {
        fun windTime(sense: Int): Float {
            val (run, foe) = arena(FoeKind.CASTER, dx = 5f, HunterStats(10, 10, 10, 10, sense))
            run.step(1 / 60f, 0f, 0f)
            return foe.timer
        }
        assertThat(windTime(30)).isGreaterThan(windTime(0) * 1.3f)
    }

    @Test
    fun aGateOnlySpawnsItsOwnFamiliesPlusItsBoss() {
        val mix = listOf(FoeKind.SWARM, FoeKind.CASTER)
        (1L..6L).forEach { seed ->
            val run = GateRun(GateGenerator.generate(seed, GateRank.D), HunterStats(10, 10, 10, 10, 10), threats = mix)
            run.gate.rooms.filter { it.role == RoomRole.FIGHT || it.role == RoomRole.ELITE }.forEach { room ->
                run.foes.clear()
                run.hunter.x = room.bounds.x + room.bounds.width / 2f
                run.hunter.y = room.bounds.y + room.bounds.height / 2f
                run.step(1 / 60f, 0f, 0f)
                assertWithMessage("seed $seed room ${room.index}").that(run.foes.map { it.kind }.toSet()).isNotEmpty()
                assertThat(mix).containsAtLeastElementsIn(run.foes.map { it.kind }.toSet())
                run.foes.forEach { it.hp = 0 }
                run.step(1 / 60f, 0f, 0f)
            }
        }
    }

    @Test
    fun swarmsComeInPacks() {
        val run = GateRun(GateGenerator.generate(3), HunterStats(10, 10, 10, 10, 10), threats = listOf(FoeKind.SWARM))
        val fight = run.gate.rooms[1]
        run.hunter.x = fight.bounds.x + fight.bounds.width / 2f
        run.hunter.y = fight.bounds.y + fight.bounds.height / 2f
        run.step(1 / 60f, 0f, 0f)
        assertThat(run.foes.size).isEqualTo(3 * Foe.SWARM_PACK)
    }

    @Test
    fun adaptiveDifficultyScalesEnemyHealth() {
        fun hp(difficulty: Float): Int {
            val run = GateRun(GateGenerator.generate(3), HunterStats(10, 10, 10, 10, 10), difficulty = difficulty)
            val fight = run.gate.rooms[1]
            run.hunter.x = fight.bounds.x + fight.bounds.width / 2f
            run.hunter.y = fight.bounds.y + fight.bounds.height / 2f
            run.step(1 / 60f, 0f, 0f)
            return run.foes.sumOf { it.maxHp }
        }
        assertThat(hp(1.15f).toFloat()).isWithin(hp(1f) * 0.02f).of(hp(1f) * 1.15f)
        assertThat(hp(0.85f)).isLessThan(hp(1f))
    }

    @Test
    fun eachRankIsAStepAndNoMixDominates() {
        // Bot results, Dec 2026, 8 seeds, all five stats equal to power / 5. GateBoard.recommended is green at
        // E 30, D 60 and C 120; this keeps those numbers honest.
        val mixes = listOf(
            listOf(FoeKind.SKIRMISHER, FoeKind.BRUTE),
            listOf(FoeKind.SWARM, FoeKind.CASTER),
            listOf(FoeKind.SWARM, FoeKind.SKIRMISHER),
            listOf(FoeKind.BRUTE, FoeKind.CASTER, FoeKind.SWARM),
        )
        fun wins(rank: GateRank, power: Int, mix: List<FoeKind>): Int {
            val s = power / 5
            return (1L..8L).count { seed ->
                GateRunTest().autopilot(GateRun(GateGenerator.generate(seed, rank), HunterStats(s, s, s, s, s), threats = mix)).state == RunState.CLEARED
            }
        }
        mixes.forEach { mix ->
            assertWithMessage("D at 60, $mix").that(wins(GateRank.D, 60, mix)).isAtLeast(7)
            assertWithMessage("C at 120, $mix").that(wins(GateRank.C, 120, mix)).isAtLeast(7)
            assertWithMessage("C at 60, $mix").that(wins(GateRank.C, 60, mix)).isAtMost(3)
        }
    }
}
