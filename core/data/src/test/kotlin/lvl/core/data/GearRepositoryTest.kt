package lvl.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import lvl.core.data.db.LvlDatabase
import lvl.core.stats.EquipSlot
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
    }

    @After fun close() = db.close()

    @Test fun aClearedRunDropsGearAndAFallDropsNothing() = runTest {
        val drops = gear.finishRun(runSeed = 7, rank = 'E', cleared = true, useCharge = false, durationMillis = 90_000)
        assertThat(drops).hasSize(2)
        assertThat(gear.finishRun(runSeed = 8, rank = 'E', cleared = false, useCharge = true, durationMillis = 30_000)).isEmpty()
        val state = gear.observe().first()
        assertThat(state.armory.owned.map { it.id }).containsExactlyElementsIn(drops.map { it.id })
        assertThat(state.runs.map { it.cleared }).containsExactly(true, false).inOrder()
        // Stored as rolled: reading back gives identical items.
        assertThat(state.drops).isEqualTo(drops)
    }

    @Test fun aChargeIsSpentOnlyOnAClearedRun() = runTest {
        // Two finished workouts' worth of Essence comes from training; here we only check the spend side.
        gear.finishRun(1, 'E', cleared = false, useCharge = true, durationMillis = 1)
        assertThat(gear.observe().first().runs.single().essenceSpent).isEqualTo(0)
        val drops = gear.finishRun(2, 'E', cleared = true, useCharge = true, durationMillis = 1)
        assertThat(drops).hasSize(3)
        assertThat(gear.observe().first().runs.last().essenceSpent).isEqualTo(1)
        // The board never shows a negative balance.
        assertThat(quests.observeBoard().first().essence).isEqualTo(0)
    }

    @Test fun equipUnequipAndSalvageAreRemembered() = runTest {
        val drops = (1L..6L).flatMap { gear.finishRun(it, 'E', cleared = true, useCharge = false, durationMillis = 1) }
        val item = drops.first()
        gear.equip(item.id)
        var armory = gear.observe().first().armory
        assertThat(armory.equipped.values).containsExactly(item.id)
        val slot = armory.equipped.keys.single()
        assertThat(slot.slot).isEqualTo(item.slot)
        gear.unequip(slot)
        assertThat(gear.observe().first().armory.equipped).isEmpty()
        gear.equip(item.id)
        gear.salvage(item.id)
        armory = gear.observe().first().armory
        assertThat(armory.items).doesNotContainKey(item.id)
        assertThat(armory.equipped).isEmpty()
        assertThat(armory.salvaged).isEqualTo(1)
        // A backup restore replays the same log: rebuilding changes nothing.
        log.rebuild()
        assertThat(gear.observe().first().armory).isEqualTo(armory)
    }

    @Test fun ringsCanBeWornTwice() = runTest {
        val rings = (1L..40L).flatMap { gear.finishRun(it, 'E', cleared = true, useCharge = false, durationMillis = 1) }
            .filter { it.slot == GearSlot.RING }.take(2)
        assertThat(rings).hasSize(2)
        rings.forEach { gear.equip(it.id) }
        assertThat(gear.observe().first().armory.equipped.keys).containsExactly(EquipSlot.RING_1, EquipSlot.RING_2)
    }
}
