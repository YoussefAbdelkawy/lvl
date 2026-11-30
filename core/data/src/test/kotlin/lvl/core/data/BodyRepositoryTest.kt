package lvl.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import lvl.core.data.db.LvlDatabase
import lvl.core.model.BodyMetric
import lvl.core.model.WeightUnit
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BodyRepositoryTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LvlDatabase::class.java).allowMainThreadQueries().build()
    private val clock = Clock.systemUTC()
    private val log = EventLog(db, db.sessions(), db.body(), db.activity(), clock)
    private val repo = BodyRepository(db, db.body(), log, clock)

    @After fun close() = db.close()

    @Test fun entriesSurviveARebuildAndDeletesStayDeleted() = runTest {
        repo.log(BodyMetric.BODYWEIGHT, 80.0, at = 1)
        repo.log(BodyMetric.BODYWEIGHT, 79.5, at = 2)
        repo.log(BodyMetric.WAIST, 84.0, at = 3)
        val first = repo.observeAll().first().first()
        repo.delete(first.id)
        log.rebuild()
        val after = repo.observeAll().first()
        assertThat(after.map { it.metric to it.value }).containsExactly(BodyMetric.BODYWEIGHT to 79.5, BodyMetric.WAIST to 84.0).inOrder()
    }

    @Test(expected = IllegalArgumentException::class)
    fun nonsenseValuesAreRefused() = runTest { repo.log(BodyMetric.BODYWEIGHT, -1.0) }

    @Test fun unitsConvertBothWays() {
        assertThat(BodyMetric.WAIST.toDisplay(2.54 * 32, WeightUnit.LB)).isWithin(1e-9).of(32.0)
        assertThat(BodyMetric.WAIST.toStored(32.0, WeightUnit.LB)).isWithin(1e-9).of(81.28)
        assertThat(BodyMetric.BODYWEIGHT.toStored(176.0, WeightUnit.LB)).isWithin(1e-6).of(79.83225712)
        assertThat(BodyMetric.BODY_FAT.toDisplay(15.0, WeightUnit.LB)).isEqualTo(15.0)
        assertThat(BodyMetric.WAIST.unitLabel(WeightUnit.LB)).isEqualTo("in")
    }
}
