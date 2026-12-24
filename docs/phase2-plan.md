# Phase 2: Gates, milestone map

Goal from the spec: Hunt, then Tower; 3–4 enemy types; E–C ranks; gear with % stats; Essence; the death rule;
the Awakening tutorial gate. Runs last 3–8 minutes. Open-source pieces are listed in
[design/phase2-open-source-survey.md](design/phase2-open-source-survey.md).

Each milestone ships as its own PRs and ends with something Master can play from the test APK.

| # | Milestone | What you can do on the phone | New pieces |
|---|---|---|---|
| M1 ✓ | Walkable E-rank Gate | Tap Gates, enter a seeded dungeon of 6 rooms (entrance, fight, choice, fight, elite, boss), move with a thumb stick, walls block you, reach the boss portal to clear | `:game:core` (pure Kotlin) with room templates and the seeded generator; `GateGame` rendering with a following camera |
| M2 ✓ | Combat in rooms | Doors lock when you enter a fight room; Skirmishers and Brutes spawn; auto attack, dodge, Shield Bash and Ground Slam from the demo; the Warden boss; a healing shrine in the choice room; HP and death | Combat sim in `:game:core` (stats → damage, speed, dodge as in the demo's `derive`), gdx-ai pathfinding and steering |
| M3 ✓ | Look and feel | Sprites, hit flashes, screen shake, telegraph rings, SFX and music | Art pack, KTX assets, shapedrawer, texture atlas, LDtk-drawn room chunks |
| M4 ✓ | Rewards | Clear screen with loot; gear with % stats; Essence; losing loot on death | `RunResult` carries loot; Room tables for gear and Essence in `:core:data` |
| M5 ✓ | Skills from stats | Skill unlocks driven by STR/VIT/AGI/STA/SENSE; 2–3 equipped skills | Small ability system (cost, cooldown, targeting, effects) |
| M6 ✓ | Gate Board and ranks | Daily board of 3–5 gates, E–C ranks with green/yellow/red badges against Power Rating; Caster and Swarm enemies | Board generator, rank scaling, adaptive difficulty 0.85–1.15× |
| M7 ✓ | Hunt and Tower formats, Awakening | One-big-monster Hunt (~4 min); Tower floors; the 3-minute tutorial gate after the first workout | Format rules on top of the generator |

## M3 notes

Free only (Dec 21): game feel and audio made in code; see ADR 0020. Icons and character art come later.

## M7 notes

Hunt, Tower (with 1-of-3 buffs between floors, Master's call on Dec 24) and the Awakening are in; see ADR 0019.

## M6 notes

The Gate Board, ranks E to C against Power Rating, Swarm and Caster enemies, and hidden adaptive difficulty;
see ADR 0018.

## M5 notes

Skills come on Weapons and Relics and unlock with training levels; see ADR 0017.

## M4 notes

Built to the loot/gear/Essence proposal Master decided on 2026-12-21
(https://claude.ai/artifact/FmWGt5LutPSEFq5JCQWKzF):

- Gear rules are pure functions in `core:stats` (`Gear.kt`). There are 5 worn slots and Common to Mythic rarity, each
  with 1 to 3 affixes of "+x% of a stat" (Common 2-3% up to Mythic 5-7%). Worn gear adds at most **+25% per stat in
  total**, refining included.
- An item's level is the hunter's level when it drops. Once you outgrow it, it gives its share times item level /
  hunter level, so it "stops scaling" until re-attuned.
- A clear drops 1 to 3 items plus Shards. SENSE nudges the odds toward Rare. Bad-luck protection guarantees an Epic
  every 10 clears and a Legendary every 40. A fall drops nothing.
- **Essence comes only from training** (workout 3, daily quest 1, weekly quest 3). It is spent at the **Forge**:
  re-attune for 2, refine +1 to +5 for 1/2/3/5/8 (each step +10% of every affix), and reroll an affix for 3 plus
  5 Shards. Nothing can fail. This replaces the spec's per-run Essence charges.
- Salvage gives Shards by rarity (1, 2, 4, 8, 15, 25).
- Runs, drops and every Forge action are events in the log, so there's no new table and no migration.
- The 12 new buffs and debuffs and +1 Essence per PR followed in a second PR (ADR 0016).
- Left for later:
  - Epic+ signature effects.
  - Auto-salvage, cosmetics/Codex loot, and Hunt crafting (M7).

## M2 notes

- The choice room holds a one-time healing shrine for now. Between-room boons were rejected in the design phase;
  what the choice room offers long-term (gear pick, risk/reward door) is still open.
- Pacing: a scripted bot clears E gates in about 50–70 s at stats 6–10. People explore and fight less efficiently,
  so expect 2–4 minutes. Longer formats (Tower, Hunt) in M7 bring runs to the spec's 3–8 minutes.

## M1 details

- `:game:core` is a plain JVM module (no libGDX, no Android) so the generator is unit-tested quickly and can later
  run balance simulations.
- Generator: a seeded random walk places 6 rooms on a coarse grid in the spec's beat order. Each room picks a
  hand-made template (ASCII) that fits its role. Corridors join each room to the next, so the run is a line with
  no dead ends; Tower and Hunt will reuse the same pieces.
- Same seed, same gate, so party "same seed" challenges work later.
- `GateGame` draws floor, walls, doors and the boss portal with `ShapeRenderer` in the System palette, follows the
  hunter with a camera, and uses a floating thumb stick like the demo. AGI already changes move speed.
