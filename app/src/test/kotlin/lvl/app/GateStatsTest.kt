package lvl.app

import com.google.common.truth.Truth.assertThat
import lvl.core.stats.HunterState
import lvl.core.stats.RecoveryStatus
import lvl.core.stats.Stat
import lvl.core.stats.StatValue
import org.junit.Test

class GateStatsTest {
    private fun state(levels: List<Int>, recovery: RecoveryStatus = RecoveryStatus.NONE) = HunterState(
        stats = Stat.entries.zip(levels).associate { (s, l) -> s to StatValue(0.0, l, 0.0) },
        groups = emptyMap(),
        level = 0,
        build = "",
        form = emptyMap(),
        activeWeeks = 0,
        recovery = recovery,
    )

    @Test
    fun levelsGoInStatOrder() {
        assertThat(gateStats(state(listOf(23, 19, 8, 12, 11))).toList()).containsExactly(23, 19, 8, 12, 11).inOrder()
    }

    @Test
    fun wornGearAddsItsPercent() {
        val ring = lvl.core.stats.GearItem("r", "Iron Band", lvl.core.stats.GearSlot.RING, lvl.core.stats.Rarity.RARE, 1, listOf(lvl.core.stats.Affix(Stat.STR, 10.0)))
        val armory = lvl.core.stats.Armory().dropped(listOf(ring)).equip("r")
        assertThat(gateStats(state(listOf(20, 10, 10, 10, 10)), armory)[0]).isEqualTo(22)
        assertThat(gateStats(state(listOf(20, 10, 10, 10, 10)), lvl.core.stats.Armory().dropped(listOf(ring)))[0]).isEqualTo(20)
    }

    @Test
    fun missingStatsCountAsZero() {
        val s = state(emptyList())
        assertThat(gateStats(s).toList()).containsExactly(0, 0, 0, 0, 0)
    }
}
