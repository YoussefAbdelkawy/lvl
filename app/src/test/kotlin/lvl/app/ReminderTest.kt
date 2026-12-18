package lvl.app

import com.google.common.truth.Truth.assertThat
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import lvl.app.sync.ReminderWorker
import lvl.core.data.Settings
import org.junit.Test

class ReminderTest {
    private val monday = LocalDate.of(2026, 12, 14)
    private val s = Settings(onboarded = true, trainingDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))

    private fun remind(
        day: LocalDate = monday, settings: Settings = s, pinned: Boolean = false, trained: Boolean = false,
        open: Boolean = false, unanswered: Int = 0,
    ) = ReminderWorker.shouldRemind(settings, day, pinned, trained, open, unanswered)

    @Test fun onlyOnTrainingDaysNotYetTrained() {
        assertThat(remind()).isTrue()
        assertThat(remind(day = monday.plusDays(1))).isFalse() // Tuesday is a rest day
        assertThat(remind(day = monday.plusDays(1), pinned = true)).isTrue() // a routine day pinned to Tuesday
        assertThat(remind(trained = true)).isFalse()
        assertThat(remind(open = true)).isFalse()
    }

    @Test fun offWhenTurnedOffOrBeforeOnboarding() {
        assertThat(remind(settings = s.copy(reminderOn = false))).isFalse()
        assertThat(remind(settings = s.copy(onboarded = false))).isFalse()
    }

    @Test fun twoIgnoredDropsToWeekly() {
        val wednesday = monday.plusDays(2)
        assertThat(remind(day = wednesday, unanswered = 1)).isTrue()
        assertThat(remind(day = wednesday, unanswered = 2)).isFalse()
        assertThat(remind(day = monday, unanswered = 5)).isTrue()
    }

    @Test fun nextSlotIsTodayIfAheadElseTomorrow() {
        val morning = LocalDateTime.of(2026, 12, 14, 9, 0)
        assertThat(ReminderWorker.delayUntilNext(morning, 17 * 60)).isEqualTo(Duration.ofHours(8))
        assertThat(ReminderWorker.delayUntilNext(morning.withHour(17), 17 * 60)).isEqualTo(Duration.ofHours(24))
        assertThat(ReminderWorker.delayUntilNext(morning.withHour(18), 17 * 60)).isEqualTo(Duration.ofHours(23))
    }
}
