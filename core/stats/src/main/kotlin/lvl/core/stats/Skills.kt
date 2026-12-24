package lvl.core.stats

/** Skill 1 comes from the worn Weapon, skill 2 from the worn Relic (spec section 9). */
enum class SkillSlot(val label: String) { WEAPON("Weapon"), RELIC("Relic") }

/**
 * Gate skills. Each slot has a default that is always there; the others come on Weapon and Relic drops and work once
 * the stat named in [need] reaches [needLevel] (training levels, not today's buffed numbers, so a skill never
 * flickers on and off with your sleep). [cost] is skill energy, [cooldown] seconds.
 */
enum class Skill(
    val label: String,
    val short: String,
    val slot: SkillSlot,
    val need: Stat?,
    val needLevel: Int,
    val cost: Float,
    val cooldown: Float,
    val description: String,
) {
    SHIELD_BASH("Shield Bash", "BASH", SkillSlot.WEAPON, null, 0, 25f, 3f, "A cone in front. Staggers an enemy mid wind-up."),
    CLEAVE("Cleave", "CLEAVE", SkillSlot.WEAPON, Stat.STR, 10, 25f, 3f, "A full circle around you that knocks enemies back."),
    PIERCING_LUNGE("Piercing Lunge", "LUNGE", SkillSlot.WEAPON, Stat.AGI, 10, 25f, 3.5f, "Dash forward through enemies, hitting each one, untouchable while you go."),
    TWIN_FANGS("Twin Fangs", "FANGS", SkillSlot.WEAPON, Stat.AGI, 25, 20f, 2.5f, "Two fast strikes on the nearest enemy, with a much higher critical chance."),
    GROUND_SLAM("Ground Slam", "SLAM", SkillSlot.RELIC, null, 0, 40f, 7f, "A big ring around you."),
    SECOND_WIND("Second Wind", "HEAL", SkillSlot.RELIC, Stat.STA, 10, 40f, 12f, "Heal 15% of your health."),
    IRON_SKIN("Iron Skin", "IRON", SkillSlot.RELIC, Stat.VIT, 15, 35f, 10f, "Take half damage for 4 seconds."),
    STILLNESS("Stillness", "STILL", SkillSlot.RELIC, Stat.SENSE, 10, 35f, 9f, "Enemies near you move and wind up at half speed for 3 seconds."),
    HUNTERS_MARK("Hunter's Mark", "MARK", SkillSlot.RELIC, Stat.SENSE, 25, 30f, 8f, "The nearest enemy takes 50% more damage for 6 seconds."),
    ;

    val default get() = this == SHIELD_BASH || this == GROUND_SLAM

    fun unlocked(levels: Map<Stat, Int>): Boolean = need == null || (levels[need] ?: 0) >= needLevel

    val requirement: String get() = if (need == null) "Always available" else "Needs ${need.name} $needLevel"

    companion object {
        fun defaultFor(slot: SkillSlot) = if (slot == SkillSlot.WEAPON) SHIELD_BASH else GROUND_SLAM

        /** Skills that can come on gear for a slot (the defaults never need to drop). */
        fun dropsFor(slot: SkillSlot) = entries.filter { it.slot == slot && !it.default }
    }
}
