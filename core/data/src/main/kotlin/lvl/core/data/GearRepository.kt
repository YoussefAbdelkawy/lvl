package lvl.core.data

import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import lvl.core.data.db.SessionDao
import lvl.core.stats.Affix
import lvl.core.stats.Armory
import lvl.core.stats.EquipSlot
import lvl.core.stats.GearItem
import lvl.core.stats.GearSlot
import lvl.core.stats.LootEngine
import lvl.core.stats.Rarity
import lvl.core.stats.Stat

/** A finished gate run as the Gates screen shows it. */
data class RunRecord(
    val runSeed: Long,
    val rank: String,
    val cleared: Boolean,
    val essenceSpent: Int,
    val durationMillis: Long,
    val drops: List<GearItem>,
    val at: Long,
)

data class GearState(
    val armory: Armory = Armory(),
    /** Every drop ever, oldest first (salvaged ones too), for bad-luck protection. */
    val drops: List<GearItem> = emptyList(),
    val runs: List<RunRecord> = emptyList(),
) {
    val lastRun: RunRecord? get() = runs.lastOrNull()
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
        val drops = mutableListOf<GearItem>()
        val runs = mutableListOf<RunRecord>()
        rows.forEach { row ->
            when (val e = runCatching { eventJson.decodeFromString(Event.serializer(), row.payload) }.getOrNull()) {
                is Event.GateRun -> {
                    val items = e.drops.mapNotNull { it.toItem() }
                    drops += items
                    armory = armory.dropped(items)
                    runs += RunRecord(e.runSeed, e.rank, e.cleared, e.essenceSpent, e.durationMillis, items, e.at)
                }
                is Event.GearEquipped -> armory = armory.equip(e.itemId, enumOrNull<EquipSlot>(e.slot))
                is Event.GearUnequipped -> enumOrNull<EquipSlot>(e.slot)?.let { armory = armory.unequip(it) }
                is Event.GearSalvaged -> armory = armory.salvage(e.itemId)
                else -> Unit
            }
        }
        GearState(armory, drops, runs)
    }.flowOn(Dispatchers.Default)

    /**
     * Records a finished run and returns what dropped. A cleared run with [useCharge] spends one Essence charge and
     * drops one extra, better-rolled item; a fall drops nothing and spends nothing.
     */
    suspend fun finishRun(runSeed: Long, rank: Char, cleared: Boolean, useCharge: Boolean, durationMillis: Long): List<GearItem> {
        val state = observe().first()
        val level = hunter.observeState().first().level
        val charged = cleared && useCharge
        val drops = LootEngine.roll(runSeed, rank, cleared, charged, level, LootEngine.sinceRare(state.drops))
        log.record(
            Event.GateRun(
                runSeed = runSeed,
                rank = rank.toString(),
                cleared = cleared,
                essenceSpent = if (charged) 1 else 0,
                durationMillis = durationMillis,
                drops = drops.map { it.toDrop() },
                at = clock.millis(),
            ),
        )
        return drops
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

internal fun GearItem.toDrop() = GearDrop(id, name, slot.name, rarity.name, level, affixes.map { AffixDrop(it.stat.name, it.percent) })

internal fun GearDrop.toItem(): GearItem? {
    val slot = enumOrNull<GearSlot>(slot) ?: return null
    val rarity = enumOrNull<Rarity>(rarity) ?: return null
    return GearItem(id, name, slot, rarity, level, affixes.mapNotNull { a -> enumOrNull<Stat>(a.stat)?.let { Affix(it, a.percent) } })
}
