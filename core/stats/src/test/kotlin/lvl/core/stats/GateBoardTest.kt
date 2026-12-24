package lvl.core.stats

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GateBoardTest {
    @Test fun badgesCompareRankWithPowerRating() {
        assertThat(GateBoard.badge('D', 60)).isEqualTo(Badge.GREEN)
        assertThat(GateBoard.badge('D', 45)).isEqualTo(Badge.YELLOW)
        assertThat(GateBoard.badge('D', 44)).isEqualTo(Badge.RED)
        assertThat(GateBoard.badge('C', 119)).isEqualTo(Badge.YELLOW)
        assertThat(GateBoard.badge('C', 50)).isEqualTo(Badge.RED)
        // E is never red: a brand-new hunter can always try it.
        assertThat(GateBoard.badge('E', 0)).isEqualTo(Badge.YELLOW)
        assertThat(GateBoard.badge('E', 30)).isEqualTo(Badge.GREEN)
    }

    @Test fun powerAddsUpTodaysStats() {
        assertThat(GateBoard.power(intArrayOf(10, 12, 8, 9, 11))).isEqualTo(50)
        assertThat(GateBoard.power(intArrayOf(-3, 5, 0, 0, 0))).isEqualTo(5)
    }

    @Test fun theBoardHas3To5GatesAndAlwaysASafePickAndAStretch() {
        (0L until 60L).forEach { day ->
            listOf(0, 30, 70, 130).forEach { power ->
                val board = GateBoard.today(day, power)
                assertThat(board.size).isIn(3..5)
                assertThat(board.map { it.seed }.toSet()).hasSize(board.size)
                board.forEach { assertThat(it.threats.size).isIn(2..3) }
                val badges = board.map { it.badge(power) }
                if (power >= 30) assertThat(badges).contains(Badge.GREEN)
                // At most one gate you're not ready for: the stretch.
                assertThat(badges.count { it == Badge.RED }).isAtMost(1)
                when (power) {
                    0 -> assertThat(board.map { it.rank }.toSet()).containsExactly('E')
                    30 -> assertThat(board.map { it.rank }).containsAtLeast('E', 'D')
                    70 -> assertThat(board.map { it.rank }).containsAtLeast('D', 'C')
                    130 -> assertThat(board.map { it.rank }).contains('C')
                }
            }
        }
    }

    @Test fun theBoardIsTheSameAllDayAndChangesTheNextDay() {
        assertThat(GateBoard.today(20_000, 60)).isEqualTo(GateBoard.today(20_000, 60))
        assertThat(GateBoard.today(20_001, 60)).isNotEqualTo(GateBoard.today(20_000, 60))
    }

    @Test fun everyFamilyTurnsUpOverAMonth() {
        val seen = (0L until 30L).flatMap { d -> GateBoard.today(d, 60).flatMap { it.threats } }.toSet()
        assertThat(seen).containsExactlyElementsIn(Threat.entries)
    }

    @Test fun mostDaysOfferAHuntAndATowerButNeverMoreThanOneEach() {
        val hunts = (0L until 100L).map { d -> GateBoard.today(d, 60).count { it.format == GateFormat.HUNT } }
        assertThat(hunts.max()).isEqualTo(1)
        assertThat(hunts.count { it == 1 }).isIn(55..85)
        val towers = (0L until 100L).map { d -> GateBoard.today(d, 60).count { it.format == GateFormat.TOWER } }
        assertThat(towers.max()).isEqualTo(1)
        assertThat(towers.count { it == 1 }).isIn(35..70)
        // Every board keeps at least one classic Gate.
        (0L until 100L).forEach { d -> assertThat(GateBoard.today(d, 60).map { it.format }).contains(GateFormat.GATE) }
        // The Awakening is never on the board.
        assertThat((0L until 100L).flatMap { GateBoard.today(it, 0) }.map { it.format }).doesNotContain(GateFormat.AWAKENING)
    }

    @Test fun adaptiveDifficultyStaysBetween085And115() {
        assertThat(GateBoard.difficulty(emptyList())).isEqualTo(1f)
        assertThat(GateBoard.difficulty(List(10) { false })).isWithin(1e-4f).of(0.85f)
        assertThat(GateBoard.difficulty(List(10) { true })).isWithin(1e-4f).of(1.15f)
        // Only the last five runs count.
        assertThat(GateBoard.difficulty(List(5) { false } + List(5) { true })).isWithin(1e-4f).of(1.15f)
        assertThat(GateBoard.difficulty(listOf(true, false))).isWithin(1e-4f).of(0.97f)
    }
}
