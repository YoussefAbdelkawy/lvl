package lvl.game.core

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import lvl.core.stats.Skill
import org.junit.Test

class SkillTest {
    private val stats = HunterStats(15, 15, 15, 15, 14)

    /** A run standing in a cleared-out fight room with one practice dummy [dx] tiles to the right. */
    private fun arena(skills: List<Skill>, dx: Float = 2f, kind: FoeKind = FoeKind.SKIRMISHER): Pair<GateRun, Foe> {
        val run = GateRun(GateGenerator.generate(5), stats, skills)
        val fight = run.gate.rooms[1]
        val cx = fight.bounds.x + fight.bounds.width / 2f
        val cy = fight.bounds.y + fight.bounds.height / 2f
        run.hunter.x = cx
        run.hunter.y = cy
        run.step(1 / 60f, 0f, 0f)
        run.foes.clear()
        val dummy = Foe(99, kind, cx + dx, cy, 100_000, elite = false).apply { state = FoeState.RECOVER; timer = 99f }
        run.foes += dummy
        run.hunter.faceX = 1f
        run.hunter.faceY = 0f
        run.hunter.energy = Moves.MAX_ENERGY
        run.drainEvents()
        return run to dummy
    }

    @Test
    fun skillsSpendEnergyAndGoOnCooldown() {
        val (run, _) = arena(listOf(Skill.CLEAVE, Skill.IRON_SKIN))
        run.useSkill(0)
        assertThat(run.hunter.energy).isWithin(1e-3f).of(Moves.MAX_ENERGY - Skill.CLEAVE.cost)
        assertThat(run.hunter.skillIn[0]).isEqualTo(Skill.CLEAVE.cooldown)
        val before = run.hunter.energy
        run.useSkill(0)
        assertThat(run.hunter.energy).isEqualTo(before)
    }

    @Test
    fun cleaveHitsAllAroundAndKnocksBack() {
        val (run, dummy) = arena(listOf(Skill.CLEAVE, Skill.GROUND_SLAM), dx = -1.8f)
        run.useSkill(0)
        assertThat(dummy.hp).isLessThan(100_000)
        assertThat(dummy.x).isLessThan(run.hunter.x - 1.8f)
    }

    @Test
    fun piercingLungeHitsWhatIsAheadAndCarriesYouThrough() {
        val (run, dummy) = arena(listOf(Skill.PIERCING_LUNGE, Skill.GROUND_SLAM), dx = 3.5f)
        val startX = run.hunter.x
        run.useSkill(0)
        assertThat(dummy.hp).isLessThan(100_000)
        assertThat(run.hunter.invulnerable).isGreaterThan(0f)
        repeat(30) { run.step(1 / 60f, 0f, 0f) }
        assertThat(run.hunter.x).isGreaterThan(startX + 1f)
    }

    @Test
    fun twinFangsNeedsATargetAndRefundsWithoutOne() {
        val (run, dummy) = arena(listOf(Skill.TWIN_FANGS, Skill.GROUND_SLAM), dx = 8f)
        run.useSkill(0)
        assertThat(run.hunter.energy).isEqualTo(Moves.MAX_ENERGY)
        dummy.x = run.hunter.x + 1.5f
        run.useSkill(0)
        assertThat(dummy.hp).isLessThan(100_000)
        assertThat(run.drainEvents().count { it is CombatEvent.Damage }).isEqualTo(2)
    }

    @Test
    fun secondWindHeals() {
        val (run, _) = arena(listOf(Skill.SHIELD_BASH, Skill.SECOND_WIND))
        run.hunter.hp = 100f
        run.useSkill(1)
        assertThat(run.hunter.hp).isGreaterThan(100f + run.derived.maxHp * 0.14f)
    }

    @Test
    fun ironSkinHalvesDamage() {
        fun damageTaken(iron: Boolean): Int {
            val (run, dummy) = arena(listOf(Skill.SHIELD_BASH, Skill.IRON_SKIN), dx = 1.2f, kind = FoeKind.BRUTE)
            if (iron) run.useSkill(1)
            dummy.windUp(FoeAttack.SLAM, 0.01f)
            run.step(1 / 30f, 0f, 0f)
            return run.damageTaken
        }
        val plain = damageTaken(false)
        assertThat(plain).isGreaterThan(0)
        assertThat(damageTaken(true).toFloat()).isWithin(1.01f).of(plain / 2f)
    }

    @Test
    fun stillnessSlowsWindUps() {
        val (run, dummy) = arena(listOf(Skill.SHIELD_BASH, Skill.STILLNESS), dx = 3f, kind = FoeKind.BRUTE)
        run.useSkill(1)
        dummy.windUp(FoeAttack.SLAM, 1f)
        run.step(0.5f, 0f, 0f)
        // Half speed: 0.25 s of the wind-up has passed, not 0.5.
        assertThat(dummy.timer).isWithin(0.01f).of(0.75f)
    }

    @Test
    fun aMarkedEnemyTakesHalfAgainAsMuch() {
        fun bash(mark: Boolean): Int {
            val (run, dummy) = arena(listOf(Skill.SHIELD_BASH, Skill.HUNTERS_MARK), dx = 1.5f)
            if (mark) run.useSkill(1)
            run.drainEvents()
            run.useSkill(0)
            return 100_000 - dummy.hp
        }
        // Crits are random, so compare over many tries.
        val plain = (1..40).map { bash(false) }.average()
        val marked = (1..40).map { bash(true) }.average()
        assertThat(marked / plain).isWithin(0.15).of(1.5)
    }

    @Test
    fun everyLoadoutCanClearAnEGate() {
        val bot = GateRunTest()
        for (w in Skill.entries.filter { it.slot == lvl.core.stats.SkillSlot.WEAPON }) {
            for (r in Skill.entries.filter { it.slot == lvl.core.stats.SkillSlot.RELIC }) {
                val clears = (1L..6L).count { seed -> bot.autopilot(GateRun(GateGenerator.generate(seed), HunterStats(10, 10, 10, 10, 10), listOf(w, r))).state == RunState.CLEARED }
                assertWithMessage("$w + $r").that(clears).isAtLeast(4)
            }
        }
    }
}
