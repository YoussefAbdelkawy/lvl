package lvl.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import lvl.core.data.GearRepository
import lvl.core.data.GearState
import lvl.core.data.HunterRepository
import lvl.core.data.QuestRepository
import lvl.core.stats.Armory
import lvl.core.stats.EquipSlot
import lvl.core.stats.HunterState
import lvl.core.stats.Stat
import lvl.game.RunConfig
import lvl.game.RunResult

data class GatesState(
    /** STR, VIT, AGI, STA, SENSE as the run sees them. */
    val stats: IntArray = IntArray(5),
    val essence: Int = 0,
    val gear: GearState = GearState(),
    val hunterLevel: Int = 0,
    /** Training level per stat (no buffs or gear), for skill unlocks. */
    val levels: Map<Stat, Int> = emptyMap(),
) {
    /** The two skills a run gets from the worn Weapon and Relic. */
    val skills get() = gear.armory.skills(levels)
}

@HiltViewModel
class GatesViewModel @Inject constructor(
    hunter: HunterRepository,
    quests: QuestRepository,
    private val gearRepo: GearRepository,
) : ViewModel() {
    val state = combine(hunter.observeState(), quests.observeBoard(), gearRepo.observe()) { h, board, gear ->
        GatesState(gateStats(h, gear.armory), board.essence, gear, h.level, h.stats.mapValues { it.value.level })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GatesState())

    fun config(seed: Long): RunConfig {
        val s = state.value.stats
        val (skill1, skill2) = state.value.skills
        return RunConfig(seed, s[0], s[1], s[2], s[3], s[4], skill1, skill2)
    }

    fun finish(result: RunResult) {
        // Leaving with back gives no result (seed 0): nothing to record.
        if (result.seed == 0L) return
        viewModelScope.launch { gearRepo.finishRun(result.seed, 'E', result.cleared, result.durationMillis) }
    }

    fun equip(id: String) = viewModelScope.launch { gearRepo.equip(id) }
    fun unequip(slot: EquipSlot) = viewModelScope.launch { gearRepo.unequip(slot) }
    fun salvage(id: String) = viewModelScope.launch { gearRepo.salvage(id) }
    fun reattune(id: String) = viewModelScope.launch { gearRepo.reattune(id, state.value.essence) }
    fun refine(id: String) = viewModelScope.launch { gearRepo.refine(id, state.value.essence) }
    fun reroll(id: String, index: Int) = viewModelScope.launch { gearRepo.reroll(id, index, state.value.essence) }
}

/**
 * Today's combat stats for a gate: each stat's level, times today's buff or debuff (debuffs only touch Gates), plus
 * the worn gear's percentage (at most +25%, and less for gear the hunter has outgrown).
 */
internal fun gateStats(state: HunterState, armory: Armory = Armory()): IntArray {
    val mult = state.recovery.multipliers
    return listOf(Stat.STR, Stat.VIT, Stat.AGI, Stat.STA, Stat.SENSE).map { stat ->
        ((state.stats[stat]?.level ?: 0) * (mult[stat] ?: 1.0) * (1 + armory.bonus(stat, state.level))).roundToInt().coerceAtLeast(0)
    }.toIntArray()
}
