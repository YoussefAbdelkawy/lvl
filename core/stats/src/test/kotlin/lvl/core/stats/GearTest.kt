package lvl.core.stats

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GearTest {
    private fun roll(seed: Long, rank: Char = 'E', sense: Int = 0, sinceEpic: Int = 0, sinceLegendary: Int = 0) =
        LootEngine.roll(seed, rank, cleared = true, hunterLevel = 20, sense = sense, clearsSinceEpic = sinceEpic, clearsSinceLegendary = sinceLegendary)

    private fun item(id: String, slot: GearSlot, vararg affixes: Pair<Stat, Double>, level: Int = 10, refine: Int = 0) =
        GearItem(id, id, slot, Rarity.RARE, level, affixes.map { Affix(it.first, it.second) }, refine)

    @Test
    fun dyingDropsNothing() {
        val haul = LootEngine.roll(1, 'E', cleared = false, hunterLevel = 20)
        assertThat(haul.items).isEmpty()
        assertThat(haul.shards).isEqualTo(0)
    }

    @Test
    fun aClearDropsOneToThreeItemsAndShards() {
        val counts = (1L..500L).map { roll(it) }.onEach { assertThat(it.shards).isIn(2..4) }.map { it.items.size }
        assertThat(counts.toSet()).containsExactly(1, 2, 3)
        assertThat(counts.average()).isWithin(0.15).of(1.8)
    }

    @Test
    fun sameRunSameLoot() {
        assertThat(roll(42)).isEqualTo(roll(42))
        val ids = roll(42).items.map { it.id }
        assertThat(ids.toSet()).hasSize(ids.size)
    }

    @Test
    fun affixesMatchRarity() {
        (1L..300L).flatMap { roll(it, 'S').items }.forEach { item ->
            assertThat(item.affixes).hasSize(item.rarity.affixes)
            assertThat(item.affixes.map { it.stat }.toSet()).hasSize(item.affixes.size)
            item.affixes.forEach { a ->
                assertThat(a.percent).isAtLeast(item.rarity.minPct)
                assertThat(a.percent).isAtMost(item.rarity.maxPct)
            }
            assertThat(item.level).isEqualTo(20)
        }
    }

    @Test
    fun higherRanksAndSenseGiveBetterLoot() {
        fun avg(rank: Char, sense: Int) = (1L..2000L).flatMap { roll(it, rank, sense).items }.map { it.rarity.ordinal }.average()
        assertThat(avg('C', 0)).isGreaterThan(avg('E', 0))
        assertThat(avg('E', 50)).isGreaterThan(avg('E', 0))
        assertThat(LootEngine.weights('E', 1000).sum()).isEqualTo(1000)
    }

    @Test
    fun badLuckProtectionGuaranteesEpicsAndLegendaries() {
        (1L..200L).forEach { seed ->
            assertThat(roll(seed, sinceEpic = LootEngine.EPIC_EVERY - 1).items.maxOf { it.rarity }).isAtLeast(Rarity.EPIC)
            assertThat(roll(seed, sinceLegendary = LootEngine.LEGENDARY_EVERY - 1).items.maxOf { it.rarity }).isAtLeast(Rarity.LEGENDARY)
        }
        val clears = listOf(Rarity.EPIC, Rarity.COMMON, Rarity.RARE).mapIndexed { i, r -> listOf(GearItem("$i", "x", GearSlot.RING, r, 1, emptyList())) }
        assertThat(LootEngine.clearsSince(clears, Rarity.EPIC)).isEqualTo(2)
        assertThat(LootEngine.clearsSince(clears + listOf(emptyList()), Rarity.LEGENDARY)).isEqualTo(4)
    }

    @Test
    fun equippingRingsFillsBothSlotsThenReplacesTheFirst() {
        val rings = (1..3).map { item("r$it", GearSlot.RING, Stat.STR to 3.0) }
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
    fun gearAddsAPercentOfAStatCappedAtTwentyFiveInTotal() {
        val sword = item("w", GearSlot.WEAPON, Stat.STR to 6.0, Stat.AGI to 5.0)
        var a = Armory().dropped(
            listOf(sword, item("a", GearSlot.ARMOR, Stat.STR to 7.0), item("r", GearSlot.RELIC, Stat.STR to 7.0), item("x", GearSlot.RING, Stat.STR to 7.0)),
        ).equip("w")
        assertThat(a.bonus(Stat.STR, 10)).isWithin(1e-9).of(0.06)
        assertThat(a.bonus(Stat.AGI, 10)).isWithin(1e-9).of(0.05)
        assertThat(a.bonus(Stat.VIT, 10)).isEqualTo(0.0)
        a = a.equip("a").equip("r").equip("x")
        assertThat(a.bonus(Stat.STR, 10)).isEqualTo(LootEngine.MAX_GEAR_BONUS)
    }

    @Test
    fun outgrownGearFadesUntilReattunedAndRefiningAddsTenPercentASteps() {
        val w = item("w", GearSlot.WEAPON, Stat.STR to 5.0, level = 10)
        var a = Armory().dropped(listOf(w)).equip("w")
        assertThat(a.bonus(Stat.STR, 5)).isWithin(1e-9).of(0.05)
        assertThat(a.bonus(Stat.STR, 20)).isWithin(1e-9).of(0.025)
        assertThat(Forge.canReattune(a.items.getValue("w"), 20)).isTrue()
        a = a.reattuned("w", 20)
        assertThat(a.bonus(Stat.STR, 20)).isWithin(1e-9).of(0.05)
        assertThat(Forge.canReattune(a.items.getValue("w"), 20)).isFalse()
        repeat(7) { a = a.refined("w") }
        assertThat(a.items.getValue("w").refine).isEqualTo(Forge.MAX_REFINE)
        assertThat(a.bonus(Stat.STR, 20)).isWithin(1e-9).of(0.075)
        assertThat(Forge.refineCost(a.items.getValue("w"))).isNull()
        assertThat(Forge.REFINE_COSTS.sum()).isEqualTo(19)
    }

    @Test
    fun salvageGivesShardsAndRerollsSpendThem() {
        val w = GearItem("w", "Iron Blade", GearSlot.WEAPON, Rarity.EPIC, 1, listOf(Affix(Stat.STR, 5.0), Affix(Stat.AGI, 4.0)))
        val r = item("r", GearSlot.RING, Stat.VIT to 4.0)
        var a = Armory().dropped(listOf(w, r), shards = 3).equip("w")
        a = a.rerolled("w", 1, Affix(Stat.SENSE, 6.0), Forge.REROLL_SHARDS)
        assertThat(a.items.getValue("w").affixes).containsExactly(Affix(Stat.STR, 5.0), Affix(Stat.SENSE, 6.0)).inOrder()
        assertThat(a.shards).isEqualTo(0)
        a = a.salvage("w")
        assertThat(a.items.keys).containsExactly("r")
        assertThat(a.equipped).isEmpty()
        assertThat(a.shards).isEqualTo(Rarity.EPIC.shards)
        assertThat(a.salvage("missing")).isEqualTo(a)
    }

    @Test
    fun rerolledAffixesAvoidTheItemsOtherStats() {
        val rng = kotlin.random.Random(3)
        repeat(100) {
            val a = LootEngine.affix(rng, Rarity.LEGENDARY, listOf(Stat.STR, Stat.AGI))
            assertThat(a.stat).isNoneOf(Stat.STR, Stat.AGI)
            assertThat(a.percent).isIn(com.google.common.collect.Range.closed(4.0, 6.0))
        }
    }
}
