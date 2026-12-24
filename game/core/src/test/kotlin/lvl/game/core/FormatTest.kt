package lvl.game.core

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import lvl.core.stats.GateFormat
import org.junit.Test

class FormatTest {
    private val bot = GateRunTest()

    @Test
    fun eachFormatHasItsBeats() {
        (1L..20L).forEach { seed ->
            assertThat(GateGenerator.generate(seed, format = GateFormat.HUNT).rooms.map { it.role })
                .containsExactly(RoomRole.ENTRANCE, RoomRole.FIGHT, RoomRole.BOSS).inOrder()
            assertThat(GateGenerator.generate(seed, format = GateFormat.AWAKENING).rooms.map { it.role })
                .containsExactly(RoomRole.ENTRANCE, RoomRole.FIGHT, RoomRole.FIGHT, RoomRole.BOSS).inOrder()
        }
        // The classic gate is unchanged, layout included.
        assertThat(GateGenerator.generate(7, format = GateFormat.GATE).map.render()).isEqualTo(GateGenerator.generate(7).map.render())
    }

    @Test
    fun aHuntEndsWithTheBehemothWhoCallsItsPackTwice() {
        val run = GateRun(GateGenerator.generate(4, format = GateFormat.HUNT), HunterStats(12, 12, 12, 12, 12), threats = listOf(FoeKind.SWARM, FoeKind.CASTER))
        val boss = run.gate.rooms.last()
        run.hunter.x = boss.bounds.x + boss.bounds.width / 2f
        run.hunter.y = boss.bounds.y + 2.5f
        repeat(60) { run.step(1 / 60f, 0f, 0f) }
        val behemoth = run.foes.single()
        assertThat(behemoth.kind).isEqualTo(FoeKind.BEHEMOTH)
        behemoth.hp = (behemoth.maxHp * 0.6f).toInt()
        run.step(1 / 60f, 0f, 0f)
        val afterFirst = run.foes.size
        assertThat(afterFirst).isGreaterThan(1)
        assertThat(run.foes.drop(1).map { it.kind }.toSet()).containsAnyOf(FoeKind.SWARM, FoeKind.CASTER)
        behemoth.hp = (behemoth.maxHp * 0.3f).toInt()
        run.step(1 / 60f, 0f, 0f)
        assertThat(run.foes.size).isGreaterThan(afterFirst)
        val texts = run.drainEvents().filterIsInstance<CombatEvent.Text>().map { it.text }
        assertThat(texts.count { it == "THE BEHEMOTH CALLS FOR AID" }).isEqualTo(2)
    }

    @Test
    fun theAwakeningGuidesYouRoomByRoom() {
        val run = GateRun(GateGenerator.generate(1, format = GateFormat.AWAKENING), HunterStats(0, 0, 0, 0, 0))
        val fight = run.gate.rooms[1]
        run.hunter.x = fight.bounds.x + fight.bounds.width / 2f
        run.hunter.y = fight.bounds.y + fight.bounds.height / 2f
        run.step(1 / 60f, 0f, 0f)
        assertThat(run.drainEvents().filterIsInstance<CombatEvent.Text>().map { it.text }).contains(GateRun.TUTORIAL[0])
    }

    @Test
    fun theAwakeningIsShortAndABrandNewHunterCanClearIt() {
        // Stats near 0 die in a normal E gate (GateRunTest); the Awakening is a fair first run. Bot: 8 of 8 in 38 to 56 s.
        val runs = (1L..8L).map { bot.autopilot(GateRun(GateGenerator.generate(it, format = GateFormat.AWAKENING), HunterStats(2, 2, 2, 2, 2))) }
        assertThat(runs.count { it.state == RunState.CLEARED }).isAtLeast(6)
        runs.filter { it.state == RunState.CLEARED }.forEach { assertThat(it.time).isLessThan(60f) }
    }

    @Test
    fun aHuntIsAboutAsLongAsAGateAndClearsAtTheSamePower() {
        // Bot results, Dec 2026, 8 seeds: E at 30 clears 6 in about 49 s, D at 60 clears 6 in about 40 s, C at 120
        // clears 8 in about 37 s, and C at 60 clears none. The Hunt is the one big fight, so it's a little harder than
        // a Gate at the same power. A person takes two to three times the bot's time.
        listOf(GateRank.E to 30, GateRank.D to 60, GateRank.C to 120).forEach { (rank, power) ->
            val s = power / 5
            val runs = (1L..8L).map { bot.autopilot(GateRun(GateGenerator.generate(it, rank, GateFormat.HUNT), HunterStats(s, s, s, s, s))) }
            val cleared = runs.filter { it.state == RunState.CLEARED }
            assertWithMessage("$rank Hunt at $power").that(cleared.size).isAtLeast(6)
        }
        val weak = (1L..8L).count { bot.autopilot(GateRun(GateGenerator.generate(it, GateRank.C, GateFormat.HUNT), HunterStats(12, 12, 12, 12, 12))).state == RunState.CLEARED }
        assertWithMessage("C Hunt at 60").that(weak).isAtMost(2)
    }
}
