package lvl.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import lvl.core.data.RunRecord
import lvl.core.designsystem.EmptyState
import lvl.core.designsystem.GlowPanel
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.Panel
import lvl.core.designsystem.SectionLabel
import lvl.core.designsystem.formatClock
import lvl.core.stats.EquipSlot
import lvl.core.stats.GearItem
import lvl.core.stats.Rarity
import lvl.game.RunContract

@Composable
fun GatesScreen(onHealthCheck: () -> Unit, vm: GatesViewModel = hiltViewModel()) {
    if (!BuildConfig.DEBUG) {
        EmptyState("Gates", "Gates are being built (Phase 2). Your training already powers your hunter.", Modifier.fillMaxSize())
        return
    }
    val state by vm.state.collectAsStateWithLifecycle()
    // Remembered across the trip into the game, so the result knows whether a charge was meant to be used.
    var useCharge by rememberSaveable { mutableStateOf(true) }
    val game = rememberLauncherForActivityResult(RunContract()) { r -> vm.finish(r, useCharge) }
    val armory = state.gear.armory

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            GlowPanel(Modifier.fillMaxWidth()) {
                SectionLabel("E-rank Gate · test build")
                val s = state.stats
                Text("STR ${s[0]} · VIT ${s[1]} · AGI ${s[2]} · STA ${s[3]} · SENSE ${s[4]}", color = LvlColors.Muted)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Use an Essence charge")
                        Text(
                            "You have ${state.essence}. Clearing with a charge drops an extra item and rolls better. A fall refunds it.",
                            color = LvlColors.Muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(useCharge && state.essence > 0, { useCharge = it }, enabled = state.essence > 0)
                }
                Button({ game.launch(vm.config(System.currentTimeMillis())) }, Modifier.fillMaxWidth()) { Text("Enter the Gate") }
            }
        }
        state.gear.lastRun?.let { run -> item { LastRun(run) } }
        item {
            Panel(Modifier.fillMaxWidth()) {
                SectionLabel("Equipped")
                EquipSlot.entries.forEach { slot ->
                    val item = armory.worn[slot]
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(slot.label, color = LvlColors.Muted, modifier = Modifier.weight(0.3f))
                        if (item == null) {
                            Text("Empty", color = LvlColors.Muted, modifier = Modifier.weight(0.7f))
                        } else {
                            Column(Modifier.weight(0.55f)) { ItemText(item) }
                            TextButton({ vm.unequip(slot) }) { Text("Remove") }
                        }
                    }
                }
            }
        }
        item { SectionLabel("Bag (${armory.bag.size})") }
        if (armory.bag.isEmpty()) {
            item { Text("Clear a Gate to find gear.", color = LvlColors.Muted) }
        }
        items(armory.bag.sortedByDescending { it.rarity }, key = { it.id }) { item ->
            Panel(Modifier.fillMaxWidth()) {
                ItemText(item)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ vm.equip(item.id) }) { Text("Equip") }
                    OutlinedButton({ vm.salvage(item.id) }) { Text("Salvage") }
                }
            }
        }
        item {
            Panel(Modifier.fillMaxWidth()) {
                SectionLabel("Tech checks (debug builds only)")
                OutlinedButton(onHealthCheck, Modifier.fillMaxWidth()) { Text("Health Connect: last 7 days") }
            }
        }
    }
}

@Composable
private fun LastRun(run: RunRecord) {
    Panel(Modifier.fillMaxWidth()) {
        SectionLabel("Last run")
        if (run.cleared) {
            Text("Cleared in ${formatClock(run.durationMillis / 1000)}" + if (run.essenceSpent > 0) " · 1 Essence charge used" else "")
            run.drops.forEach { ItemText(it) }
        } else {
            Text("You fell. Only that run's loot is lost; your training and gear are safe.", color = LvlColors.Muted)
        }
    }
}

@Composable
private fun ItemText(item: GearItem) {
    Text("${item.name} · ${item.rarity.label} ${item.slot.label}", color = item.rarity.color)
    Text(
        item.affixes.joinToString("  ") { "+${it.percent}% ${it.stat.name}" } + "  · Lv ${item.level}",
        color = LvlColors.Muted,
        style = MaterialTheme.typography.bodySmall,
    )
}

private val Rarity.color: Color
    get() = when (this) {
        Rarity.COMMON -> LvlColors.Text
        Rarity.UNCOMMON -> LvlColors.Green
        Rarity.RARE -> LvlColors.Accent
        Rarity.EPIC -> Color(0xFFB78BFF)
        Rarity.LEGENDARY -> LvlColors.Gold
        Rarity.MYTHIC -> LvlColors.Red
    }
