package lvl.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import lvl.core.data.HunterRepository
import lvl.core.stats.HunterState
import lvl.core.stats.Stat
import lvl.game.RunConfig

/** Today's combat stats for a gate: each stat's level times today's buff or debuff (spec: debuffs only touch Gates). */
@HiltViewModel
class GatesViewModel @Inject constructor(hunter: HunterRepository) : ViewModel() {
    val stats = hunter.observeState().map(::gateStats)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), IntArray(5))

    fun config(seed: Long): RunConfig {
        val s = stats.value
        return RunConfig(seed, s[0], s[1], s[2], s[3], s[4])
    }
}

internal fun gateStats(state: HunterState): IntArray {
    val mult = state.recovery.multipliers
    return listOf(Stat.STR, Stat.VIT, Stat.AGI, Stat.STA, Stat.SENSE).map { stat ->
        ((state.stats[stat]?.level ?: 0) * (mult[stat] ?: 1.0)).roundToInt().coerceAtLeast(0)
    }.toIntArray()
}
