package lvl.core.stats

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GearTest {
    private fun roll(seed: Long, rank: Char = 'E', charged: Boolean = false, sinceRare: Int = 0) =
        LootEngine.roll(seed, rank, cleared = true, charged = charged, hunterLevel = 20, sinceRare = sinceRare)

    @Test
    fun dyingDropsNothing() {
        assertThat(LootEngine.roll(1, 'E', cleared = false, charged = true, hunterLevel = 20, sinceRare = 0)).isEmpty()
    }

    @Test
    fun aClearDropsTwoAndAChargeAddsOne() {
        assertThat(roll(1)).hasSize(LootEngine.BASE_DROPS)
        assertThat(roll(1, charged = true)).hasSize(LootEngine.BASE_DROPS + 1)
    }

    @Test
    fun sameRunSameLoot() {
        assertThat(roll(42)).isEqualTo(roll(42))
        assertThat(roll(42).map { it.id }.toSet()).hasSize(2)
    }

    @Test
    fun affixesMatchRarity() {
        (1L..300L).flatMap { roll(it, 'C', charged = true) }.forEach { item ->
            assertThat(item.affixes).hasSize(item.rarity.affixes)
            assertThat(item.affixes.map { it.stat }.toSet()).hasSize(item.affixes.size)
            item.affixes.forEach { a ->
                assertThat(a.percent).isAtLeast(item.rarity.minPct)
                assertThat(a.percent).isAtMost(item.rarity.maxPct * 1.3 + 0.1)
            }
        }
    }

    @Test
    fun chargesAndHigherRanksGiveBetterLoot() {
        fun avg(rank: Char, charged: Boolean) =
            (1L..2000L).flatMap { roll(it, rank, charged) }.map { it.rarity.ordinal }.average()
        assertThat(avg('E', true)).isGreaterThan(avg('E', false))
        assertThat(avg('C', false)).isGreaterThan(avg('E', false))
    }

    @Test
    fun badLuckProtectionGuaranteesARare() {
        (1L..200L).forEach { seed ->
            val first = roll(seed, sinceRare = LootEngine.PITY_AFTER - 1).first()
            assertThat(first.rarity).isAtLeast(Rarity.RARE)
        }
        val history = listOf(Rarity.RARE, Rarity.COMMON, Rarity.UNCOMMON).mapIndexed { i, r ->
            GearItem("$i", "x", GearSlot.RING, r, 1, emptyList())
        }
        assertThat(LootEngine.sinceRare(history)).isEqualTo(2)
    }

    @Test
    fun equippingRingsFillsBothSlotsThenReplacesTheFirst() {
        val rings = (1..3).map { GearItem("r$it", "Ring $it", GearSlot.RING, Rarity.COMMON, 1, listOf(Affix(Stat.STR, 3.0))) }
        var a = Armory().dropped(rings)
        a = a.equip("r1").equip("r2")
        assertThat(a.equipped).containsExactly(EquipSlot.RING_1, "r1", EquipSlot.RING_2, "r2")
        a = a.equip("r3")
        assertThat(a.equipped).containsExactly(EquipSlot.RING_1, "r3", EquipSlot.RING_2, "r2")
        // Moving a worn ring to the other slot doesn't wear it twice.
        a = a.equip("r2", EquipSlot.RING_1)
        assertThat(a.equipped).containsExactly(EquipSlot.RING_1, "r2")
        assertThat(a.bag.map { it.id }).containsExactly("r1", "r3")
    }

    @Test
    fun gearAddsAPercentOfAStatWithACap() {
        val sword = GearItem("w", "Iron Blade", GearSlot.WEAPON, Rarity.MYTHIC, 1, listOf(Affix(Stat.STR, 18.0), Affix(Stat.AGI, 10.0)))
        val armor = GearItem("a", "Iron Plate", GearSlot.ARMOR, Rarity.MYTHIC, 1, listOf(Affix(Stat.STR, 18.0)))
        val relic = GearItem("r", "Iron Orb", GearSlot.RELIC, Rarity.MYTHIC, 1, listOf(Affix(Stat.STR, 18.0)))
        var a = Armory().dropped(listOf(sword, armor, relic)).equip("w")
        assertThat(a.bonus(Stat.STR)).isWithin(1e-9).of(0.18)
        assertThat(a.bonus(Stat.AGI)).isWithin(1e-9).of(0.10)
        assertThat(a.bonus(Stat.VIT)).isEqualTo(0.0)
        a = a.equip("a").equip("r")
        assertThat(a.bonus(Stat.STR)).isEqualTo(LootEngine.MAX_GEAR_BONUS)
    }

    @Test
    fun salvagingRemovesAndUnequips() {
        val w = GearItem("w", "Iron Blade", GearSlot.WEAPON, Rarity.COMMON, 1, listOf(Affix(Stat.STR, 3.0)))
        val a = Armory().dropped(listOf(w)).equip("w").salvage("w")
        assertThat(a.items).isEmpty()
        assertThat(a.equipped).isEmpty()
        assertThat(a.salvaged).isEqualTo(1)
        assertThat(a.salvage("missing")).isEqualTo(a)
    }
}
