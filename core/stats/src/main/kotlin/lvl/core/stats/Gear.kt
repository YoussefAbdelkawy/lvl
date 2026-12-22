package lvl.core.stats

import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/** Where an item goes. Rings fit either ring slot. */
enum class GearSlot(val label: String) { WEAPON("Weapon"), ARMOR("Armor"), RELIC("Relic"), RING("Ring") }

/** The five places a hunter wears gear (spec section 9). */
enum class EquipSlot(val slot: GearSlot, val label: String) {
    WEAPON(GearSlot.WEAPON, "Weapon"),
    ARMOR(GearSlot.ARMOR, "Armor"),
    RELIC(GearSlot.RELIC, "Relic"),
    RING_1(GearSlot.RING, "Ring"),
    RING_2(GearSlot.RING, "Ring"),
}

enum class Rarity(val label: String, val affixes: Int, val minPct: Double, val maxPct: Double) {
    COMMON("Common", 1, 2.0, 4.0),
    UNCOMMON("Uncommon", 1, 3.0, 6.0),
    RARE("Rare", 2, 5.0, 8.0),
    EPIC("Epic", 2, 7.0, 11.0),
    LEGENDARY("Legendary", 3, 10.0, 14.0),
    MYTHIC("Mythic", 3, 13.0, 18.0),
}

/** "+8% Strength": a share of the hunter's own stat, so gear grows with training and never replaces it. */
data class Affix(val stat: Stat, val percent: Double)

data class GearItem(
    val id: String,
    val name: String,
    val slot: GearSlot,
    val rarity: Rarity,
    /** The hunter's level when it dropped (spec: gear level follows yours). */
    val level: Int,
    val affixes: List<Affix>,
)

/**
 * Gate drops, as pure functions of the run. Rolled once when a run ends and then stored as facts, so tuning these
 * numbers later never changes gear someone already owns.
 */
object LootEngine {
    /** No stat can gain more than this from gear: training stays the main source of power. */
    const val MAX_GEAR_BONUS = 0.5

    /** After this many drops with nothing Rare or better, the next one is at least Rare. */
    const val PITY_AFTER = 8

    /** Items for a cleared gate: one from the elite room, one from the boss. An Essence charge adds a third. */
    const val BASE_DROPS = 2

    private val NAMES = mapOf(
        GearSlot.WEAPON to listOf("Blade", "Axe", "Spear", "Gauntlets", "Hammer"),
        GearSlot.ARMOR to listOf("Coat", "Plate", "Vest", "Mantle"),
        GearSlot.RELIC to listOf("Sigil", "Idol", "Orb", "Totem"),
        GearSlot.RING to listOf("Band", "Ring", "Loop", "Seal"),
    )
    private val PREFIX = mapOf(
        Stat.STR to "Iron",
        Stat.VIT to "Stalwart",
        Stat.AGI to "Swift",
        Stat.STA to "Enduring",
        Stat.SENSE to "Keen",
    )

    /**
     * Rarity weights (out of 1000) by gate rank, Common to Mythic. Higher ranks shift toward better items;
     * an Essence charge shifts one more step.
     */
    fun weights(rank: Char, charged: Boolean): IntArray {
        val step = "EDCBAS".indexOf(rank.uppercaseChar()).coerceAtLeast(0) + if (charged) 1 else 0
        val table = arrayOf(
            intArrayOf(560, 300, 115, 22, 3, 0),
            intArrayOf(420, 340, 180, 50, 9, 1),
            intArrayOf(300, 340, 250, 85, 22, 3),
            intArrayOf(200, 310, 300, 140, 42, 8),
            intArrayOf(120, 260, 330, 190, 80, 20),
            intArrayOf(60, 200, 330, 240, 130, 40),
            intArrayOf(30, 150, 320, 270, 170, 60),
        )
        return table[min(step, table.lastIndex)]
    }

    /**
     * What a run drops. Dying drops nothing (spec: you lose only that run's loot). [sinceRare] counts the hunter's
     * drops since their last Rare or better, for bad-luck protection.
     */
    fun roll(
        runSeed: Long,
        rank: Char,
        cleared: Boolean,
        charged: Boolean,
        hunterLevel: Int,
        sinceRare: Int,
    ): List<GearItem> {
        if (!cleared) return emptyList()
        val rng = Random(runSeed xor 0x10070L)
        val count = BASE_DROPS + if (charged) 1 else 0
        var dry = sinceRare
        return List(count) { i ->
            var rarity = pickRarity(rng, weights(rank, charged))
            if (dry + 1 >= PITY_AFTER && rarity < Rarity.RARE) rarity = Rarity.RARE
            dry = if (rarity >= Rarity.RARE) 0 else dry + 1
            item("$runSeed-$i", rng, rarity, hunterLevel)
        }
    }

    /** Drops since the last Rare or better. [drops] is every drop ever, oldest first, salvaged ones included. */
    fun sinceRare(drops: List<GearItem>): Int = drops.asReversed().takeWhile { it.rarity < Rarity.RARE }.size

    private fun pickRarity(rng: Random, weights: IntArray): Rarity {
        var roll = rng.nextInt(weights.sum())
        Rarity.entries.forEachIndexed { i, r ->
            roll -= weights[i]
            if (roll < 0) return r
        }
        return Rarity.COMMON
    }

    private fun item(id: String, rng: Random, rarity: Rarity, level: Int): GearItem {
        val slot = GearSlot.entries.random(rng)
        val stats = Stat.entries.shuffled(rng).take(rarity.affixes)
        // Higher-level drops roll slightly higher: +1% of the roll per 10 levels, at most +30%.
        val levelBoost = 1.0 + min(0.3, level.coerceAtLeast(0) / 1000.0)
        val affixes = stats.map { s ->
            val pct = rarity.minPct + rng.nextDouble() * (rarity.maxPct - rarity.minPct)
            Affix(s, ((pct * levelBoost) * 10).roundToInt() / 10.0)
        }
        val name = "${PREFIX.getValue(affixes.first().stat)} ${NAMES.getValue(slot).random(rng)}"
        return GearItem(id, name, slot, rarity, level.coerceAtLeast(0), affixes)
    }
}

/** What the hunter owns and wears, rebuilt from gear facts in order. */
data class Armory(
    val items: Map<String, GearItem> = emptyMap(),
    val equipped: Map<EquipSlot, String> = emptyMap(),
    val salvaged: Int = 0,
) {
    val owned: List<GearItem> get() = items.values.toList()
    val worn: Map<EquipSlot, GearItem> get() = equipped.mapNotNull { (s, id) -> items[id]?.let { s to it } }.toMap()
    val bag: List<GearItem> get() = items.values.filter { it.id !in equipped.values }

    /** Total gear bonus on a stat, as a fraction (0.12 = +12%), capped at [LootEngine.MAX_GEAR_BONUS]. */
    fun bonus(stat: Stat): Double =
        min(LootEngine.MAX_GEAR_BONUS, worn.values.sumOf { item -> item.affixes.filter { it.stat == stat }.sumOf { it.percent } } / 100.0)

    fun dropped(new: List<GearItem>) = copy(items = items + new.associateBy { it.id })

    /** Puts an item on. With no [target], a ring goes to the first empty ring slot, else replaces Ring 1. */
    fun equip(itemId: String, target: EquipSlot? = null): Armory {
        val item = items[itemId] ?: return this
        val slot = target?.takeIf { it.slot == item.slot } ?: when (item.slot) {
            GearSlot.WEAPON -> EquipSlot.WEAPON
            GearSlot.ARMOR -> EquipSlot.ARMOR
            GearSlot.RELIC -> EquipSlot.RELIC
            GearSlot.RING -> listOf(EquipSlot.RING_1, EquipSlot.RING_2).firstOrNull { it !in equipped } ?: EquipSlot.RING_1
        }
        // Wearing it in one ring slot takes it out of the other.
        val cleaned = equipped.filterValues { it != itemId }
        return copy(equipped = cleaned + (slot to itemId))
    }

    fun unequip(slot: EquipSlot) = copy(equipped = equipped - slot)

    fun salvage(itemId: String): Armory {
        if (itemId !in items) return this
        return copy(items = items - itemId, equipped = equipped.filterValues { it != itemId }, salvaged = salvaged + 1)
    }
}
