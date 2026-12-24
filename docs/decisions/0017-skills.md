# 0017: Skills come on gear and unlock with training

Status: accepted, 2026-12-24 (Phase 2, M5).

## Context

The spec says "Weapon (sets skill 1) ... Relic (sets skill 2)" and "skill unlocks driven by STR/VIT/AGI/STA/SENSE".
Until now every run had Shield Bash and Ground Slam.

## Decision

- `core:stats/Skills.kt` defines 9 skills, with a default for each slot that needs nothing:
  - Weapon (skill 1): Shield Bash (default), Cleave (STR 10), Piercing Lunge (AGI 10), Twin Fangs (AGI 25).
  - Relic (skill 2): Ground Slam (default), Second Wind (STA 10), Iron Skin (VIT 15), Stillness (SENSE 10),
    Hunter's Mark (SENSE 25).
- Every Weapon and Relic drop rolls one of its slot's non-default skills. The worn Weapon's skill and the worn
  Relic's skill are used once the hunter's **training** level in that stat meets the need. Buffs and gear don't
  count, so a skill never flickers on and off with your sleep. Until then the slot's default is used.
- `game:core` now depends on `core:stats` (both pure JVM), so the skill list lives in one place. `GateRun.useSkill(slot)`
  runs the effect. `RunConfig` passes the two skill names, and anything unknown falls back to the defaults.
- SENSE's skill power scales every skill's damage and Second Wind's heal, as the spec says.

## Consequences

- Loot now matters for how you play, not only for your numbers: you chase a Weapon with the skill you want, and
  training unlocks it.
- Gear from before skills has no skill and gives the default, so nothing stored has to change.
- Balance check: the autopilot bot clears at least 4 of 6 E gates at stats of 10 with every one of the 20 loadouts.
- Left for later: Epic+ signature effects (the proposal's "change how you play" effects) and a Forge action that
  rerolls a skill.
