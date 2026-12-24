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

/** Affix counts and ranges from the gear proposal Master signed off on 2026-12-21. Salvage gives [shards]. */
enum class Rarity(val label: String, val affixes: Int, val minPct: Double, val maxPct: Double, val shards: Int) {
    COMMON("Common", 1, 2.0, 3.0, 1),
    UNCOMMON("Uncommon", 1, 3.0, 5.0, 2),
    RARE("Rare", 2, 3.0, 5.0, 4),
    EPIC("Epic", 2, 4.0, 6.0, 8),
    LEGENDARY("Legendary", 3, 4.0, 6.0, 15),
    MYTHIC("Mythic", 3, 5.0, 7.0, 25),
}

/** "+4% STR": a share of the hunter's own trained stat, so gear can never stand in for training. */
data class Affix(val stat: Stat, val percent: Double)

data class GearItem(
    val id: String,
    val name: String,
    val slot: GearSlot,
    val rarity: Rarity,
    /** The hunter's level when it dropped or was last re-attuned. */
    val level: Int,
    val affixes: List<Affix>,
    /** Forge refine steps, 0 to [Forge.MAX_REFINE]. Each adds 10% of every affix's value. */
    val refine: Int = 0,
    /** Weapons set skill 1 and Relics skill 2. Null on other slots and on gear from before skills. */
    val skill: Skill? = null,
) {
    /**
     * How much of this item counts for a hunter at [hunterLevel]. An item stops scaling at its own level: once you
     * outgrow it, it keeps giving what it gave then, which as a share of your stat shrinks until you re-attune it.
     */
    fun scale(hunterLevel: Int): Double = if (hunterLevel <= level || hunterLevel <= 0) 1.0 else level.coerceAtLeast(1).toDouble() / hunterLevel

    /** The affix as it works right now, after refining and level scaling, in percent. */
    fun effective(affix: Affix, hunterLevel: Int): Double = affix.percent * (1 + 0.1 * refine) * scale(hunterLevel)
}

/**
 * Gate drops, as pure functions of the run. Rolled once when a run ends and then stored as facts, so tuning these
 * numbers later never changes gear someone already owns.
 */
object LootEngine {
    /** All worn gear together, refining included, adds at most this to any one stat. Training is the way past it. */
    const val MAX_GEAR_BONUS = 0.25

    /** Bad-luck protection, counted in cleared gates: an Epic at least every 10, a Legendary at least every 40. */
    const val EPIC_EVERY = 10
    const val LEGENDARY_EVERY = 40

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
     * Rarity weights (out of 1000) by gate rank, Common to Mythic. SENSE moves a little weight from Common to Rare
     * (2 per level, at most 100), as the spec says.
     */
    fun weights(rank: Char, sense: Int = 0): IntArray {
        val step = "EDCBAS".indexOf(rank.uppercaseChar()).coerceAtLeast(0)
        val table = arrayOf(
            intArrayOf(560, 300, 115, 22, 3, 0),
            intArrayOf(420, 340, 180, 50, 9, 1),
            intArrayOf(300, 340, 250, 85, 22, 3),
            intArrayOf(200, 310, 300, 140, 42, 8),
            intArrayOf(120, 260, 330, 190, 80, 20),
            intArrayOf(60, 200, 330, 240, 130, 40),
        )
        val w = table[step].copyOf()
        val shift = min(min(100, sense.coerceAtLeast(0) * 2), w[0])
        w[0] -= shift
        w[2] += shift
        return w
    }

    /** What a clear gives besides gear. */
    data class Haul(val items: List<GearItem>, val shards: Int)

    /**
     * What a run drops. Dying drops nothing (spec: you lose only that run's loot). A clear gives the boss's item, often
     * the elite's, sometimes a third, plus a few Shards. [clearsSinceEpic] and [clearsSinceLegendary] count earlier
     * clears without one, for bad-luck protection.
     */
    fun roll(
        runSeed: Long,
        rank: Char,
        cleared: Boolean,
        hunterLevel: Int,
        sense: Int = 0,
        clearsSinceEpic: Int = 0,
        clearsSinceLegendary: Int = 0,
    ): Haul {
        if (!cleared) return Haul(emptyList(), 0)
        val rng = Random(runSeed xor 0x10070L)
        val count = 1 + (if (rng.nextDouble() < 0.6) 1 else 0) + (if (rng.nextDouble() < 0.2) 1 else 0)
        val rarities = MutableList(count) { pickRarity(rng, weights(rank, sense)) }
        // The guarantee upgrades the first drop: the boss's.
        if (clearsSinceLegendary + 1 >= LEGENDARY_EVERY && rarities.none { it >= Rarity.LEGENDARY }) {
            rarities[0] = Rarity.LEGENDARY
        } else if (clearsSinceEpic + 1 >= EPIC_EVERY && rarities.none { it >= Rarity.EPIC }) {
            rarities[0] = Rarity.EPIC
        }
        val rankStep = "EDCBAS".indexOf(rank.uppercaseChar()).coerceAtLeast(0)
        val shards = 2 + rng.nextInt(3) + rankStep * 2
        return Haul(rarities.mapIndexed { i, r -> item("$runSeed-$i", rng, r, hunterLevel) }, shards)
    }

    /** Clears since the last one that dropped [atLeast] or better. [clears] is each clear's drops, oldest first. */
    fun clearsSince(clears: List<List<GearItem>>, atLeast: Rarity): Int =
        clears.asReversed().takeWhile { drops -> drops.none { it.rarity >= atLeast } }.size

    /** A fresh affix for a stat the item doesn't already have, in its rarity's range. */
    fun affix(rng: Random, rarity: Rarity, exclude: Collection<Stat>): Affix {
        val stat = (Stat.entries - exclude.toSet()).ifEmpty { Stat.entries }.random(rng)
        val pct = rarity.minPct + rng.nextDouble() * (rarity.maxPct - rarity.minPct)
        return Affix(stat, (pct * 10).roundToInt() / 10.0)
    }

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
        val affixes = mutableListOf<Affix>()
        repeat(rarity.affixes) { affixes += affix(rng, rarity, affixes.map { it.stat }) }
        val name = "${PREFIX.getValue(affixes.first().stat)} ${NAMES.getValue(slot).random(rng)}"
        val skill = when (slot) {
            GearSlot.WEAPON -> Skill.dropsFor(SkillSlot.WEAPON).random(rng)
            GearSlot.RELIC -> Skill.dropsFor(SkillSlot.RELIC).random(rng)
            else -> null
        }
        return GearItem(id, name, slot, rarity, level.coerceAtLeast(0), affixes, skill = skill)
    }
}

/**
 * The Forge: where gym-earned Essence makes gear better. Nothing can fail and nothing is ever lost (proposal decided
 * 2026-12-21; it replaces the spec's per-run Essence charges).
 */
object Forge {
    const val REATTUNE_COST = 2
    const val MAX_REFINE = 5
    /** Essence for refine steps +1 to +5 (19 in all). */
    val REFINE_COSTS = intArrayOf(1, 2, 3, 5, 8)
    const val REROLL_ESSENCE = 3
    const val REROLL_SHARDS = 5

    fun refineCost(item: GearItem): Int? = REFINE_COSTS.getOrNull(item.refine)

    fun canReattune(item: GearItem, hunterLevel: Int) = hunterLevel > item.level
}

/** What the hunter owns and wears, rebuilt from gear facts in order. */
data class Armory(
    val items: Map<String, GearItem> = emptyMap(),
    val equipped: Map<EquipSlot, String> = emptyMap(),
    /** Shards on hand: from clears and salvage, spent on rerolls. */
    val shards: Int = 0,
) {
    val owned: List<GearItem> get() = items.values.toList()
    val worn: Map<EquipSlot, GearItem> get() = equipped.mapNotNull { (s, id) -> items[id]?.let { s to it } }.toMap()
    val bag: List<GearItem> get() = items.values.filter { it.id !in equipped.values }

    /** Total gear bonus on a stat, as a fraction (0.12 = +12%), capped at [LootEngine.MAX_GEAR_BONUS]. */
    fun bonus(stat: Stat, hunterLevel: Int): Double = min(
        LootEngine.MAX_GEAR_BONUS,
        worn.values.sumOf { item -> item.affixes.filter { it.stat == stat }.sumOf { item.effective(it, hunterLevel) } } / 100.0,
    )

    /**
     * The two skills a Gate run gets: the worn Weapon's and Relic's, when the hunter's [levels] meet their need, else
     * the slot's default.
     */
    fun skills(levels: Map<Stat, Int>): Pair<Skill, Skill> {
        fun pick(slot: EquipSlot, skillSlot: SkillSlot) =
            worn[slot]?.skill?.takeIf { it.slot == skillSlot && it.unlocked(levels) } ?: Skill.defaultFor(skillSlot)
        return pick(EquipSlot.WEAPON, SkillSlot.WEAPON) to pick(EquipSlot.RELIC, SkillSlot.RELIC)
    }

    fun dropped(new: List<GearItem>, shards: Int = 0) = copy(items = items + new.associateBy { it.id }, shards = this.shards + shards)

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
        val item = items[itemId] ?: return this
        return copy(items = items - itemId, equipped = equipped.filterValues { it != itemId }, shards = shards + item.rarity.shards)
    }

    fun reattuned(itemId: String, level: Int) = update(itemId) { it.copy(level = maxOf(it.level, level)) }

    fun refined(itemId: String) = update(itemId) { it.copy(refine = min(Forge.MAX_REFINE, it.refine + 1)) }

    fun rerolled(itemId: String, index: Int, affix: Affix, shardCost: Int): Armory {
        val item = items[itemId] ?: return this
        if (index !in item.affixes.indices) return this
        return update(itemId) { it.copy(affixes = it.affixes.toMutableList().also { a -> a[index] = affix }) }
            .copy(shards = (shards - shardCost).coerceAtLeast(0))
    }

    private fun update(itemId: String, f: (GearItem) -> GearItem): Armory {
        val item = items[itemId] ?: return this
        return copy(items = items + (itemId to f(item)))
    }
}
