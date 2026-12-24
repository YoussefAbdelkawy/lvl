package lvl.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import lvl.core.data.db.LvlDatabase
import lvl.core.model.PlannedExercise
import lvl.core.model.PlannedSet
import lvl.core.model.Routine
import lvl.core.model.RoutineDay
import lvl.core.stats.EquipSlot
import lvl.core.stats.Forge
import lvl.core.stats.GearSlot
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GearRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, LvlDatabase::class.java).allowMainThreadQueries().build()
    private val clock = Clock.systemDefaultZone()
    private val log = EventLog(db, db.sessions(), db.body(), db.activity(), clock)
    private val settings = SettingsRepository(context)
    private val exercises = ExerciseRepository(context, db.exercises(), settings)
    private val routines = RoutineRepository(db.routines())
    private val sessions = SessionRepository(db, db.sessions(), routines, exercises, clock, log)
    private val history = HistoryRepository(db.sessions())
    private val hunter = HunterRepository(db, history, exercises, db.activity(), log, clock, settings)
    private val quests = QuestRepository(db.sessions(), hunter, history, sessions, exercises, settings, log, clock)
    private val gear = GearRepository(db.sessions(), hunter, log, clock)

    @Before fun setUp() = runTest {
        settings.clear()
        exercises.seedCatalogue()
        routines.save(Routine(name = "R", active = true, days = listOf(RoutineDay(name = "A", exercises = listOf(
            PlannedExercise("og:0043", List(3) { PlannedSet(reps = 5, weightKg = 100.0) }),
        )))))
    }

    @After fun close() = db.close()

    private suspend fun essence() = quests.observeBoard().first().essence

    private suspend fun workout() {
        val w = sessions.start(sessions.nextDay())
        sessions.active()!!.sets.forEach { sessions.logSet(it.id) }
        sessions.finish(w)
    }

    @Test fun aClearedRunDropsGearAndAFallDropsNothing() = runTest {
        val haul = gear.finishRun(runSeed = 7, rank = 'E', cleared = true, durationMillis = 90_000)
        assertThat(haul.items.size).isIn(1..3)
        assertThat(haul.shards).isGreaterThan(0)
        val fall = gear.finishRun(runSeed = 8, rank = 'E', cleared = false, durationMillis = 30_000)
        assertThat(fall.items).isEmpty()
        val state = gear.observe().first()
        // Stored as rolled: reading back gives identical items.
        assertThat(state.armory.owned).containsExactlyElementsIn(haul.items)
        assertThat(state.armory.shards).isEqualTo(haul.shards)
        assertThat(state.runs.map { it.cleared }).containsExactly(true, false).inOrder()
        assertThat(state.clears).containsExactly(haul.items)
    }

    @Test fun aBoardRunRemembersItsGateAndRank() = runTest {
        gear.finishRun(runSeed = 99, rank = 'D', cleared = true, durationMillis = 60_000, gateSeed = 1234)
        val run = gear.observe().first().runs.single()
        assertThat(run.gateSeed).isEqualTo(1234)
        assertThat(run.rank).isEqualTo("D")
    }

    @Test fun theForgeSpendsGymEssence() = runTest {
        val item = gear.finishRun(1, 'E', cleared = true, durationMillis = 1).items.first()
        // Nothing earned yet, so nothing can be bought.
        assertThat(gear.refine(item.id, essence())).isFalse()
        workout()
        val earned = essence()
        assertThat(earned).isEqualTo(QuestRepository.WORKOUT_ESSENCE)
        // The item dropped before the hunter awakened, so it can be re-attuned to the new level.
        assertThat(gear.reattune(item.id, essence())).isTrue()
        assertThat(gear.refine(item.id, essence())).isTrue()
        assertThat(essence()).isEqualTo(earned - Forge.REATTUNE_COST - Forge.REFINE_COSTS[0])
        val after = gear.observe().first().armory.items.getValue(item.id)
        assertThat(after.refine).isEqualTo(1)
        assertThat(after.level).isEqualTo(hunter.observeState().first().level)
        // Out of Essence: the next step (2) is refused and nothing is recorded.
        assertThat(gear.refine(item.id, essence())).isFalse()
        assertThat(gear.observe().first().armory.items.getValue(item.id).refine).isEqualTo(1)
    }

    @Test fun rerollSpendsShardsAndEssence() = runTest {
        repeat(3) { workout() }
        val items = (1L..4L).flatMap { gear.finishRun(it, 'E', cleared = true, durationMillis = 1).items }
        val item = items.first()
        val shards = gear.observe().first().armory.shards
        assertThat(shards).isAtLeast(Forge.REROLL_SHARDS)
        val before = essence()
        assertThat(gear.reroll(item.id, 0, before, seed = 99)).isTrue()
        val after = gear.observe().first().armory
        assertThat(after.shards).isEqualTo(shards - Forge.REROLL_SHARDS)
        assertThat(after.items.getValue(item.id).affixes).hasSize(item.affixes.size)
        assertThat(essence()).isEqualTo(before - Forge.REROLL_ESSENCE)
    }

    @Test fun equipUnequipAndSalvageAreRemembered() = runTest {
        val drops = (1L..6L).flatMap { gear.finishRun(it, 'E', cleared = true, durationMillis = 1).items }
        val item = drops.first()
        gear.equip(item.id)
        var armory = gear.observe().first().armory
        assertThat(armory.equipped.values).containsExactly(item.id)
        val slot = armory.equipped.keys.single()
        assertThat(slot.slot).isEqualTo(item.slot)
        gear.unequip(slot)
        assertThat(gear.observe().first().armory.equipped).isEmpty()
        gear.equip(item.id)
        val shards = gear.observe().first().armory.shards
        gear.salvage(item.id)
        armory = gear.observe().first().armory
        assertThat(armory.items).doesNotContainKey(item.id)
        assertThat(armory.equipped).isEmpty()
        assertThat(armory.shards).isEqualTo(shards + item.rarity.shards)
        // A backup restore replays the same log: rebuilding changes nothing.
        log.rebuild()
        assertThat(gear.observe().first().armory).isEqualTo(armory)
    }

    @Test fun ringsCanBeWornTwice() = runTest {
        val rings = (1L..40L).flatMap { gear.finishRun(it, 'E', cleared = true, durationMillis = 1).items }
            .filter { it.slot == GearSlot.RING }.take(2)
        assertThat(rings).hasSize(2)
        rings.forEach { gear.equip(it.id) }
        assertThat(gear.observe().first().armory.equipped.keys).containsExactly(EquipSlot.RING_1, EquipSlot.RING_2)
    }
}
