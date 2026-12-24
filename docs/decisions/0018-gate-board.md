# 0018: The Gate Board, ranks E to C, and two new enemy families

Status: accepted, 2026-12-24 (Phase 2, M6).

## Context

Spec §8: the Gate Board offers 3 to 5 rolled gates that re-roll daily. Gates are ranked and compared with your
**Power Rating** (stats × gear), never your Hunter Rank, with green, yellow or red badges. Each gate mixes 2 or 3
enemy families, each countered by a stat. Hidden adaptive difficulty (0.85 to 1.15×) works only within a rank.
Until now the app had one button for an E gate of Skirmishers and Brutes.

## Decision

- `core:stats/GateBoard.kt` (pure, shared by the app and the game):
  - `Threat`: Brutes (STR), Swarms (VIT), Skirmishers (AGI), Casters (SENSE). Attrition (STA) is still to come.
  - Power Rating is today's five gate stats added up, buffs, debuffs and gear included.
  - Green from E 30, D 60, C 120. Yellow from 75% of that. E is never red.
  - `today(epochDay, power)`: 3 to 5 gates seeded by the local date. It always has a gate at your highest green
    rank and one rank above it. A brand-new hunter gets an all-E board.
  - `difficulty(recent)`: starts at 1.0; each of the last 5 runs at that rank moves it −0.06 for a loss or +0.03 for a
    clear, clamped to 0.85 to 1.15. It scales enemy health and damage, and is never shown.
- `game:core`:
  - Swarm: packs of 3 small biters with a quick, short-reach bite.
  - Caster: keeps 3.5 to 7 tiles away, marks a circle where you stand, then blasts it. SENSE stretches the warning
    by up to 50% (`Derived.tellTime`), which is the spec's "revealing enemy tells".
  - `GateRun` takes the gate's families and difficulty; fight and elite rooms spawn only those families. C rank is
    5 enemies a room after the first and hits harder than before (health 1.3×, damage 1.15×), so each rank is a real
    step.
- Runs carry rank, families and difficulty through `RunConfig`, and rank back through `RunResult`. The run event
  gets an optional `gateSeed` so the board can show "Cleared today". The loot seed mixes in the time so replaying
  a gate never repeats its drops.

## Balance check

The autopilot bot, 8 seeds, all stats equal to power / 5, with 4 mixes (Skirmisher + Brute, Swarm + Caster,
Swarm + Skirmisher, Brute + Caster + Swarm) clears at least 7 of 8 D gates at 60 and C gates at 120, and at most 3 of
8 C gates at 60. No mix stands out. `EnemyTest.eachRankIsAStepAndNoMixDominates` keeps that true.

## Left for later

- Gate modifiers (the spec's "format × biome × enemy mix × modifier"), the Attrition family, and B to S ranks.
