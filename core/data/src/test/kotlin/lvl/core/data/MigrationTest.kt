package lvl.core.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import lvl.core.data.db.LvlDatabase
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Every schema version, from the first, must migrate to the latest without losing data.
 * When adding version N: export its schema, then extend [migratesEveryVersionToLatest] by one step.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), LvlDatabase::class.java)

    private val name = "migration-test"

    @Test
    fun migratesEveryVersionToLatest() {
        helper.createDatabase(name, 1).use { db ->
            db.execSQL("INSERT INTO exercise VALUES ('og:0025','Barbell Bench Press','BARBELL','CHEST','TRICEPS','WEIGHT_REPS','STRENGTH','','[]',0)")
            db.execSQL("INSERT INTO routine (id, name, notes, active, createdAt) VALUES (1, 'Mine', '', 1, 0)")
            db.execSQL("INSERT INTO routine_day (routineId, position, name, weekdays, exercises) VALUES (1, 0, 'A', 1, '[]')")
        }
        helper.runMigrationsAndValidate(name, 2, true).use { db ->
            db.query("SELECT name FROM routine").use { c -> c.moveToFirst(); assertThat(c.getString(0)).isEqualTo("Mine") }
            db.query("SELECT COUNT(*) FROM exercise").use { c -> c.moveToFirst(); assertThat(c.getInt(0)).isEqualTo(1) }
            db.query("SELECT COUNT(*) FROM workout").use { c -> c.moveToFirst(); assertThat(c.getInt(0)).isEqualTo(0) }
            db.execSQL("INSERT INTO workout VALUES ('w1', 1, NULL, 'A', 0, 1, 'UTC', 'LIVE', 'FINISHED', NULL)")
            db.execSQL("INSERT INTO event (type, at, zone, payload) VALUES ('workout_finished', 1, 'UTC', '{}')")
        }
        helper.runMigrationsAndValidate(name, 3, true).use { db ->
            db.query("SELECT COUNT(*) FROM workout").use { c -> c.moveToFirst(); assertThat(c.getInt(0)).isEqualTo(1) }
            db.query("SELECT COUNT(*) FROM event").use { c -> c.moveToFirst(); assertThat(c.getInt(0)).isEqualTo(1) }
            db.query("SELECT COUNT(*) FROM body_metric").use { c -> c.moveToFirst(); assertThat(c.getInt(0)).isEqualTo(0) }
            db.execSQL("INSERT INTO body_metric VALUES ('b1', 'BODYWEIGHT', 80.0, 1)")
        }
        helper.runMigrationsAndValidate(name, 4, true).use { db ->
            db.query("SELECT value FROM body_metric").use { c -> c.moveToFirst(); assertThat(c.getDouble(0)).isEqualTo(80.0) }
            db.query("SELECT COUNT(*) FROM activity_day").use { c -> c.moveToFirst(); assertThat(c.getInt(0)).isEqualTo(0) }
            db.execSQL("INSERT INTO activity_day (day, steps, cardioMinutes, avgHeartRate) VALUES ('2026-12-01', 9000, 30, 140)")
        }
        helper.runMigrationsAndValidate(name, 5, true).use { db ->
            db.query("SELECT steps, sleepMinutes, hrvMs, restingHr FROM activity_day").use { c ->
                c.moveToFirst()
                assertThat(c.getLong(0)).isEqualTo(9000)
                assertThat(c.isNull(1) && c.isNull(2) && c.isNull(3)).isTrue()
            }
        }
        helper.runMigrationsAndValidate(name, 6, true).use { db ->
            db.query("SELECT steps, bedtimeMinute, awakeMinutes, deepRemMinutes FROM activity_day").use { c ->
                c.moveToFirst()
                assertThat(c.getLong(0)).isEqualTo(9000)
                assertThat(c.isNull(1) && c.isNull(2) && c.isNull(3)).isTrue()
            }
        }
    }
}
