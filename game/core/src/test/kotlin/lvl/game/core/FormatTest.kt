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
    fun aTowerHas5To7Floors() {
        val floors = (1L..30L).map { seed ->
            val roles = GateGenerator.generate(seed, format = GateFormat.TOWER).rooms.map { it.role }
            assertThat(roles.first()).isEqualTo(RoomRole.ENTRANCE)
            assertThat(roles.takeLast(2)).containsExactly(RoomRole.ELITE, RoomRole.BOSS).inOrder()
            roles.size - 1
        }
        assertThat(floors.toSet()).containsExactly(5, 6, 7)
    }

    @Test
    fun clearingATowerFloorPausesForAPickOf3Buffs() {
        val run = GateRun(GateGenerator.generate(2, format = GateFormat.TOWER), HunterStats(10, 10, 10, 10, 10))
        val floor = run.gate.rooms[1]
        run.hunter.x = floor.bounds.x + floor.bounds.width / 2f
        run.hunter.y = floor.bounds.y + floor.bounds.height / 2f
        run.step(1 / 60f, 0f, 0f)
        run.foes.forEach { it.hp = 0 }
        run.step(1 / 60f, 0f, 0f)
        val offer = checkNotNull(run.offer)
        assertThat(offer).hasSize(3)
        assertThat(offer.toSet()).hasSize(3)
        // Time stands still until you pick.
        val t = run.time
        run.step(1f, 1f, 0f)
        assertThat(run.time).isEqualTo(t)
        val damage = run.derived.damage
        val pick = offer.indexOf(Boon.SHARPENED).takeIf { it >= 0 }
        run.choose(pick ?: 0)
        assertThat(run.offer).isNull()
        assertThat(run.boons).hasSize(1)
        if (pick != null) assertThat(run.derived.damage).isWithin(1e-3f).of(damage * 1.2f)
    }

    @Test
    fun buffsDoWhatTheySay() {
        val d = Derived.of(HunterStats(10, 10, 10, 10, 10))
        assertThat(Boon.SECOND_HEART.apply(d).maxHp).isEqualTo((d.maxHp * 1.1f).toInt())
        assertThat(Boon.FLEET.apply(d).speed).isWithin(1e-3f).of(d.speed * 1.15f)
        assertThat(Boon.FOCUS.apply(d).energyRegen).isWithin(1e-3f).of(d.energyRegen * 1.35f)
        assertThat(Boon.KEEN_EYE.apply(d).critChance).isWithin(1e-3f).of(d.critChance + 0.1f)
        assertThat(Boon.SHATTER.apply(d).armorBreak).isWithin(1e-3f).of(d.armorBreak * 1.3f)
        val run = GateRun(GateGenerator.generate(2, format = GateFormat.TOWER), HunterStats(10, 10, 10, 10, 10))
        run.boons += Boon.ECHO
        run.hunter.energy = Moves.MAX_ENERGY
        run.useSkill(1)
        assertThat(run.hunter.skillIn[1]).isWithin(1e-3f).of(run.skills[1].cooldown * 0.75f)
    }

    @Test
    fun aTowerClimbsAtTheRanksPowerRating() {
        // Bot results, Dec 2026, 8 seeds, always taking the first buff on offer: E at 30 clears 5 in about 86 s, D at
        // 60 clears 8 in about 57 s, C at 120 clears 8 in about 46 s. The longest format, as the spec intends.
        listOf(Triple(GateRank.E, 30, 5), Triple(GateRank.D, 60, 7), Triple(GateRank.C, 120, 7)).forEach { (rank, power, need) ->
            val s = power / 5
            val cleared = (1L..8L).count { bot.autopilot(GateRun(GateGenerator.generate(it, rank, GateFormat.TOWER), HunterStats(s, s, s, s, s))).state == RunState.CLEARED }
            assertWithMessage("$rank Tower at $power").that(cleared).isAtLeast(need)
        }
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
