package lvl.core.stats

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SkillsTest {
    private fun gear(id: String, slot: GearSlot, skill: Skill?) = GearItem(id, id, slot, Rarity.RARE, 1, listOf(Affix(Stat.STR, 3.0)), skill = skill)

    @Test fun withNoGearYouGetTheDefaults() {
        assertThat(Armory().skills(emptyMap())).isEqualTo(Skill.SHIELD_BASH to Skill.GROUND_SLAM)
    }

    @Test fun wornWeaponAndRelicSetTheSkillsOnceTrainingMeetsTheNeed() {
        val a = Armory().dropped(listOf(gear("w", GearSlot.WEAPON, Skill.PIERCING_LUNGE), gear("r", GearSlot.RELIC, Skill.STILLNESS))).equip("w").equip("r")
        assertThat(a.skills(mapOf(Stat.AGI to 9, Stat.SENSE to 9))).isEqualTo(Skill.SHIELD_BASH to Skill.GROUND_SLAM)
        assertThat(a.skills(mapOf(Stat.AGI to 10, Stat.SENSE to 9))).isEqualTo(Skill.PIERCING_LUNGE to Skill.GROUND_SLAM)
        assertThat(a.skills(mapOf(Stat.AGI to 10, Stat.SENSE to 10))).isEqualTo(Skill.PIERCING_LUNGE to Skill.STILLNESS)
        // Gear in the bag doesn't count, and old gear without a skill falls back too.
        assertThat(a.unequip(EquipSlot.WEAPON).skills(mapOf(Stat.AGI to 50)).first).isEqualTo(Skill.SHIELD_BASH)
        val old = Armory().dropped(listOf(gear("o", GearSlot.WEAPON, null))).equip("o")
        assertThat(old.skills(mapOf(Stat.AGI to 50)).first).isEqualTo(Skill.SHIELD_BASH)
    }

    @Test fun weaponsAndRelicsDropWithASkillOfTheirSlotAndOthersWithout() {
        val items = (1L..300L).flatMap { LootEngine.roll(it, 'E', cleared = true, hunterLevel = 5).items }
        items.forEach { item ->
            when (item.slot) {
                GearSlot.WEAPON -> assertThat(item.skill!!.slot).isEqualTo(SkillSlot.WEAPON)
                GearSlot.RELIC -> assertThat(item.skill!!.slot).isEqualTo(SkillSlot.RELIC)
                else -> assertThat(item.skill).isNull()
            }
            item.skill?.let { assertThat(it.default).isFalse() }
        }
        // Every non-default skill turns up.
        assertThat(items.mapNotNull { it.skill }.toSet()).containsExactlyElementsIn(Skill.entries.filter { !it.default })
    }

    @Test fun eachSlotHasADefaultThatNeedsNothing() {
        SkillSlot.entries.forEach { slot ->
            val d = Skill.defaultFor(slot)
            assertThat(d.slot).isEqualTo(slot)
            assertThat(d.unlocked(emptyMap())).isTrue()
        }
        assertThat(Skill.entries.filter { !it.default }.all { it.need != null && it.needLevel > 0 }).isTrue()
    }
}
