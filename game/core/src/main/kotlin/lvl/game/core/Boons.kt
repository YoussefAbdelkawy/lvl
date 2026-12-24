package lvl.game.core

import kotlin.math.max
import kotlin.math.min

/**
 * Tower buffs (spec §8, Master's call on Dec 24): after each Tower floor you pick 1 of 3. They last for the rest of
 * that run only, so training stays the only lasting power.
 */
enum class Boon(val title: String, val text: String) {
    SHARPENED("Sharpened Edge", "+20% damage"),
    SECOND_HEART("Second Heart", "+10% max HP and heal 30%"),
    FLEET("Fleet Foot", "+15% speed, dodge 20% sooner"),
    FOCUS("Focus", "+35% energy regen"),
    KEEN_EYE("Keen Eye", "+10% crit chance"),
    SHATTER("Shatter", "Hit armour 30% harder"),
    ECHO("Echo", "Skill cooldowns 25% shorter"),
    BLOODLUST("Bloodlust", "Heal 3% of max HP per kill"),
    ;

    /** What the buff does to the run's derived stats. ECHO and BLOODLUST work in [GateRun] instead. */
    fun apply(d: Derived): Derived = when (this) {
        SHARPENED -> d.copy(damage = d.damage * 1.2f)
        SECOND_HEART -> d.copy(maxHp = (d.maxHp * 1.1f).toInt())
        FLEET -> d.copy(speed = d.speed * 1.15f, dodgeCooldown = max(0.3f, d.dodgeCooldown * 0.8f))
        FOCUS -> d.copy(energyRegen = d.energyRegen * 1.35f)
        KEEN_EYE -> d.copy(critChance = min(0.7f, d.critChance + 0.1f))
        SHATTER -> d.copy(armorBreak = d.armorBreak * 1.3f)
        ECHO, BLOODLUST -> d
    }
}
