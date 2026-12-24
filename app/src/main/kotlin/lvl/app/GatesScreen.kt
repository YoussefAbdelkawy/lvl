package lvl.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import lvl.core.stats.Badge
import lvl.core.stats.BoardGate
import lvl.core.stats.EquipSlot
import lvl.core.stats.Forge
import lvl.core.stats.GateBoard
import lvl.core.stats.GateFormat
import lvl.core.stats.GearItem
import lvl.core.stats.Rarity
import lvl.core.stats.Skill
import lvl.core.stats.SkillSlot
import lvl.core.stats.Stat
import lvl.game.RunContract

@Composable
fun GatesScreen(onHealthCheck: () -> Unit, vm: GatesViewModel = hiltViewModel()) {
    if (!BuildConfig.DEBUG) {
        EmptyState("Gates", "Gates are being built (Phase 2). Your training already powers your hunter.", Modifier.fillMaxSize())
        return
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val game = rememberLauncherForActivityResult(RunContract()) { r -> vm.finish(r) }
    val armory = state.gear.armory

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            GlowPanel(Modifier.fillMaxWidth()) {
                SectionLabel("Gate Board · test build")
                Text("Power Rating ${state.power}", style = MaterialTheme.typography.titleLarge)
                val s = state.stats
                Text("STR ${s[0]} · VIT ${s[1]} · AGI ${s[2]} · STA ${s[3]} · SENSE ${s[4]}", color = LvlColors.Muted)
                Text("Skills: ${state.skills.first.label} · ${state.skills.second.label}")
                Text("Essence ${state.essence} · Shards ${armory.shards}", color = LvlColors.Gold)
                Text("New gates every day at midnight.", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (state.awakening) {
            item {
                Panel(Modifier.fillMaxWidth()) {
                    SectionLabel("Awakening")
                    Text(GateFormat.AWAKENING.blurb)
                    Text("Takes about 3 minutes. Hints show you the controls as you go.", color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
                    Button({ game.launch(vm.config(GateBoard.AWAKENING)) }, Modifier.fillMaxWidth()) { Text("Begin the Awakening") }
                }
            }
        }
        items(state.board, key = { "gate-" + it.seed }) { gate ->
            BoardGateCard(gate, state) { game.launch(vm.config(gate)) }
        }
        state.gear.lastRun?.let { run -> item { LastRun(run) } }
        item {
            Panel(Modifier.fillMaxWidth()) {
                SectionLabel("Equipped")
                EquipSlot.entries.filter { it !in armory.worn }.forEach { slot ->
                    Text("${slot.label}: empty", color = LvlColors.Muted)
                }
            }
        }
        items(armory.worn.entries.toList(), key = { "worn-" + it.value.id }) { (slot, item) ->
            ItemCard(item, state, vm, worn = slot.label) {
                TextButton({ vm.unequip(slot) }) { Text("Remove") }
            }
        }
        item { SectionLabel("Bag (${armory.bag.size})") }
        if (armory.bag.isEmpty()) {
            item { Text("Clear a Gate to find gear.", color = LvlColors.Muted) }
        }
        items(armory.bag.sortedByDescending { it.rarity }, key = { it.id }) { item ->
            ItemCard(item, state, vm, worn = null) {
                Button({ vm.equip(item.id) }) { Text("Equip") }
                OutlinedButton({ vm.salvage(item.id) }) { Text("Salvage +${item.rarity.shards}") }
            }
        }
        item { SkillsPanel(state) }
        item {
            Panel(Modifier.fillMaxWidth()) {
                SectionLabel("Tech checks (debug builds only)")
                OutlinedButton(onHealthCheck, Modifier.fillMaxWidth()) { Text("Health Connect: last 7 days") }
            }
        }
    }
}

/** One gate on the board: rank, badge against your Power Rating, and the enemy families it mixes. */
@Composable
private fun BoardGateCard(gate: BoardGate, state: GatesState, onEnter: () -> Unit) {
    val badge = gate.badge(state.power)
    val color = when (badge) {
        Badge.GREEN -> LvlColors.Green
        Badge.YELLOW -> LvlColors.Gold
        Badge.RED -> LvlColors.Red
    }
    Panel(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("${gate.rank}-rank ${gate.format.label}", style = MaterialTheme.typography.titleMedium)
            Text(badge.label, color = color, style = MaterialTheme.typography.labelLarge)
        }
        if (gate.format != GateFormat.GATE) Text(gate.format.blurb, style = MaterialTheme.typography.bodySmall)
        Text(gate.threats.joinToString(" · ") { "${it.label} (${it.counter.name})" }, color = LvlColors.Muted)
        gate.threats.forEach { Text(it.hint, color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall) }
        if (badge != Badge.GREEN) {
            Text(
                "Ready at Power ${GateBoard.recommended(gate.rank)}. You can still try it.",
                color = color,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (gate.seed in state.cleared) Text("Cleared today", color = LvlColors.Green, style = MaterialTheme.typography.bodySmall)
        Button(onEnter, Modifier.fillMaxWidth()) { Text("Enter ${gate.rank}-rank ${gate.format.label}") }
    }
}

@Composable
private fun LastRun(run: RunRecord) {
    Panel(Modifier.fillMaxWidth()) {
        SectionLabel("Last run")
        if (run.cleared) {
            Text("${run.rank}-rank cleared in ${formatClock(run.durationMillis / 1000)} · +${run.shards} Shards")
            run.drops.forEach { ItemText(it, hunterLevel = null, levels = null) }
        } else {
            Text("You fell. Only that run's loot is lost; your training and gear are safe.", color = LvlColors.Muted)
        }
    }
}

/** Every skill, what unlocks it, and whether you have gear that carries it. */
@Composable
private fun SkillsPanel(state: GatesState) {
    val owned = state.gear.armory.owned.mapNotNull { it.skill }.toSet()
    Panel(Modifier.fillMaxWidth()) {
        SectionLabel("Skills")
        Text(
            "Your Weapon sets skill 1 and your Relic sets skill 2. Skills come on gear and work once your training meets their need.",
            color = LvlColors.Muted,
            style = MaterialTheme.typography.bodySmall,
        )
        SkillSlot.entries.forEach { slot ->
            Text(slot.label.uppercase() + " SKILLS", color = LvlColors.Muted, style = MaterialTheme.typography.labelMedium)
            Skill.entries.filter { it.slot == slot }.forEach { skill ->
                val unlocked = skill.unlocked(state.levels)
                val status = when {
                    skill.default -> "Always yours"
                    !unlocked -> skill.requirement
                    skill in owned -> "Unlocked · you have gear with it"
                    else -> "Unlocked · find a ${slot.label} with it"
                }
                Text(skill.label, color = if (unlocked) LvlColors.Text else LvlColors.Muted)
                Text("${skill.description} $status. ${skill.cost.toInt()} energy, ${"%.1f".format(java.util.Locale.US, skill.cooldown)} s.",
                    color = LvlColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** An owned item with its actions and, when opened, the Forge. */
@Composable
private fun ItemCard(item: GearItem, state: GatesState, vm: GatesViewModel, worn: String?, actions: @Composable () -> Unit) {
    var forge by rememberSaveable(item.id) { mutableStateOf(false) }
    val essence = state.essence
    Panel(Modifier.fillMaxWidth()) {
        if (worn != null) Text("Worn · $worn", color = LvlColors.Accent, style = MaterialTheme.typography.bodySmall)
        ItemText(item, state.hunterLevel, state.levels)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            actions()
            TextButton({ forge = !forge }) { Text(if (forge) "Close Forge" else "Forge") }
        }
        if (forge) {
            if (Forge.canReattune(item, state.hunterLevel)) {
                OutlinedButton({ vm.reattune(item.id) }, enabled = essence >= Forge.REATTUNE_COST) {
                    Text("Re-attune to level ${state.hunterLevel} · ${Forge.REATTUNE_COST} Essence")
                }
            }
            val cost = Forge.refineCost(item)
            OutlinedButton({ vm.refine(item.id) }, enabled = cost != null && essence >= cost) {
                Text(if (cost == null) "Fully refined" else "Refine to +${item.refine + 1} · $cost Essence")
            }
            item.affixes.forEachIndexed { i, a ->
                OutlinedButton(
                    { vm.reroll(item.id, i) },
                    enabled = essence >= Forge.REROLL_ESSENCE && state.gear.armory.shards >= Forge.REROLL_SHARDS,
                ) { Text("Reroll ${a.stat.name} · ${Forge.REROLL_ESSENCE} Essence + ${Forge.REROLL_SHARDS} Shards") }
            }
        }
    }
}

/** Name, rarity and affixes. With a [hunterLevel], affixes show what they give right now (refine and level applied). */
@Composable
private fun ItemText(item: GearItem, hunterLevel: Int?, levels: Map<Stat, Int>?) {
    val refine = if (item.refine > 0) " +${item.refine}" else ""
    Text("${item.name}$refine · ${item.rarity.label} ${item.slot.label}", color = item.rarity.color)
    val faded = hunterLevel != null && item.scale(hunterLevel) < 1.0
    Text(
        item.affixes.joinToString("  ") { a ->
            val pct = if (hunterLevel == null) a.percent else item.effective(a, hunterLevel)
            "+${"%.1f".format(java.util.Locale.US, pct)}% ${a.stat.name}"
        } + "  · Lv ${item.level}" + if (faded) " (outgrown: re-attune)" else "",
        color = LvlColors.Muted,
        style = MaterialTheme.typography.bodySmall,
    )
    item.skill?.let { skill ->
        val locked = levels != null && !skill.unlocked(levels)
        Text(
            "${item.slot.label} skill: ${skill.label}" + if (locked) " (needs ${skill.need?.name} ${skill.needLevel}; until then you get ${Skill.defaultFor(skill.slot).label})" else "",
            color = if (locked) LvlColors.Muted else LvlColors.Accent,
            style = MaterialTheme.typography.bodySmall,
        )
    }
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
