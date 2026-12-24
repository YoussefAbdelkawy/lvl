package lvl.core.data

import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import lvl.core.data.db.SessionDao
import lvl.core.stats.Affix
import lvl.core.stats.Armory
import lvl.core.stats.EquipSlot
import lvl.core.stats.Forge
import lvl.core.stats.GearItem
import lvl.core.stats.GearSlot
import lvl.core.stats.LootEngine
import lvl.core.stats.Rarity
import lvl.core.stats.Skill
import lvl.core.stats.Stat

/** A finished gate run as the Gates screen shows it. */
data class RunRecord(
    val runSeed: Long,
    val rank: String,
    val cleared: Boolean,
    val durationMillis: Long,
    val drops: List<GearItem>,
    val shards: Int,
    val at: Long,
    val gateSeed: Long? = null,
)

data class GearState(
    val armory: Armory = Armory(),
    val runs: List<RunRecord> = emptyList(),
) {
    val lastRun: RunRecord? get() = runs.lastOrNull()

    /** Each clear's drops, oldest first, for bad-luck protection. */
    val clears: List<List<GearItem>> get() = runs.filter { it.cleared }.map { it.drops }
}

/**
 * Gear and gate runs. Like quests, these are facts in the event log with no table of their own: drops are rolled
 * once by [LootEngine] when a run ends and stored as they fell.
 */
@Singleton
class GearRepository @Inject constructor(
    private val dao: SessionDao,
    private val hunter: HunterRepository,
    private val log: EventLog,
    private val clock: Clock,
) {
    fun observe(): Flow<GearState> = dao.observeEventsOfType(GEAR_EVENT_TYPES).map { rows ->
        var armory = Armory()
        val runs = mutableListOf<RunRecord>()
        rows.forEach { row ->
            when (val e = runCatching { eventJson.decodeFromString(Event.serializer(), row.payload) }.getOrNull()) {
                is Event.GateRun -> {
                    val items = e.drops.mapNotNull { it.toItem() }
                    armory = armory.dropped(items, e.shards)
                    runs += RunRecord(e.runSeed, e.rank, e.cleared, e.durationMillis, items, e.shards, e.at, e.gateSeed)
                }
                is Event.GearEquipped -> armory = armory.equip(e.itemId, enumOrNull<EquipSlot>(e.slot))
                is Event.GearUnequipped -> enumOrNull<EquipSlot>(e.slot)?.let { armory = armory.unequip(it) }
                is Event.GearSalvaged -> armory = armory.salvage(e.itemId)
                is Event.GearReattuned -> armory = armory.reattuned(e.itemId, e.level)
                is Event.GearRefined -> armory = armory.refined(e.itemId)
                is Event.GearRerolled -> e.affix.toAffix()?.let { armory = armory.rerolled(e.itemId, e.index, it, e.shards) }
                else -> Unit
            }
        }
        GearState(armory, runs)
    }.flowOn(Dispatchers.Default)

    /** Records a finished run and returns what dropped. A fall drops nothing (spec: lose only that run's loot). */
    /**
     * Records a run and rolls its loot from [runSeed]. [gateSeed] names the board gate it was, so the board can
     * show it as cleared; the loot seed must differ per attempt so replaying a gate doesn't repeat its drops.
     */
    suspend fun finishRun(runSeed: Long, rank: Char, cleared: Boolean, durationMillis: Long, gateSeed: Long? = null): LootEngine.Haul {
        val clears = observe().first().clears
        val h = hunter.observeState().first()
        val haul = LootEngine.roll(
            runSeed = runSeed,
            rank = rank,
            cleared = cleared,
            hunterLevel = h.level,
            sense = h.stats[Stat.SENSE]?.level ?: 0,
            clearsSinceEpic = LootEngine.clearsSince(clears, Rarity.EPIC),
            clearsSinceLegendary = LootEngine.clearsSince(clears, Rarity.LEGENDARY),
        )
        log.record(
            Event.GateRun(
                runSeed = runSeed,
                rank = rank.toString(),
                cleared = cleared,
                durationMillis = durationMillis,
                drops = haul.items.map { it.toDrop() },
                shards = haul.shards,
                at = clock.millis(),
                gateSeed = gateSeed,
            ),
        )
        return haul
    }

    /** Forge: bring an item up to the hunter's level. Returns false if it can't be afforded or isn't needed. */
    suspend fun reattune(itemId: String, essence: Int): Boolean {
        val item = observe().first().armory.items[itemId] ?: return false
        val level = hunter.observeState().first().level
        if (!Forge.canReattune(item, level) || essence < Forge.REATTUNE_COST) return false
        log.record(Event.GearReattuned(itemId, level, Forge.REATTUNE_COST))
        return true
    }

    /** Forge: one refine step. */
    suspend fun refine(itemId: String, essence: Int): Boolean {
        val item = observe().first().armory.items[itemId] ?: return false
        val cost = Forge.refineCost(item) ?: return false
        if (essence < cost) return false
        log.record(Event.GearRefined(itemId, cost))
        return true
    }

    /** Forge: replace one affix with a fresh roll of the item's rarity, never a stat it already has. */
    suspend fun reroll(itemId: String, index: Int, essence: Int, seed: Long = clock.millis()): Boolean {
        val armory = observe().first().armory
        val item = armory.items[itemId] ?: return false
        if (index !in item.affixes.indices || essence < Forge.REROLL_ESSENCE || armory.shards < Forge.REROLL_SHARDS) return false
        val others = item.affixes.filterIndexed { i, _ -> i != index }.map { it.stat }
        val affix = LootEngine.affix(Random(seed xor itemId.hashCode().toLong()), item.rarity, others)
        log.record(Event.GearRerolled(itemId, index, AffixDrop(affix.stat.name, affix.percent), Forge.REROLL_ESSENCE, Forge.REROLL_SHARDS))
        return true
    }

    suspend fun equip(itemId: String, slot: EquipSlot? = null) {
        val armory = observe().first().armory
        val after = armory.equip(itemId, slot)
        val target = after.equipped.entries.firstOrNull { it.value == itemId }?.key ?: return
        if (armory.equipped[target] != itemId) log.record(Event.GearEquipped(itemId, target.name))
    }

    suspend fun unequip(slot: EquipSlot) {
        if (slot in observe().first().armory.equipped) log.record(Event.GearUnequipped(slot.name))
    }

    suspend fun salvage(itemId: String) {
        if (itemId in observe().first().armory.items) log.record(Event.GearSalvaged(itemId))
    }
}

private inline fun <reified T : Enum<T>> enumOrNull(name: String): T? = enumValues<T>().firstOrNull { it.name == name }

internal fun GearItem.toDrop() = GearDrop(id, name, slot.name, rarity.name, level, affixes.map { AffixDrop(it.stat.name, it.percent) }, skill?.name)

internal fun AffixDrop.toAffix(): Affix? = enumOrNull<Stat>(stat)?.let { Affix(it, percent) }

internal fun GearDrop.toItem(): GearItem? {
    val slot = enumOrNull<GearSlot>(slot) ?: return null
    val rarity = enumOrNull<Rarity>(rarity) ?: return null
    return GearItem(id, name, slot, rarity, level, affixes.mapNotNull { it.toAffix() }, skill = skill?.let { enumOrNull<Skill>(it) })
}
