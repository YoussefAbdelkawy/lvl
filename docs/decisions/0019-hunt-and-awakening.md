# 0019: The Hunt and Tower formats, and the Awakening

Status: accepted, 2026-12-24 (Phase 2, M7).

## Context

Spec §8 formats: **Hunt** (one big monster, ~4 min) and **Tower** (5 to 7 floors, pick 1 of 3 buffs between
floors, ~7 min). Spec "First session": the first workout ends with the
**Awakening**, which includes a 3-minute tutorial gate and a first gear drop.

## Decision

- `GateFormat` (core:stats): GATE, HUNT, AWAKENING. `GateGenerator.beats(format)` picks the rooms:
  - Gate: entrance, fight, shrine, fight, elite, boss (unchanged, same layouts).
  - Hunt: entrance, one warm-up fight, then the Behemoth.
  - Awakening: entrance, two fights, a lighter Warden.
- **Behemoth:** a bigger, slower boss with the Warden's slam and charge, a wider slam, and the gate's own enemy
  families called in at 2/3 and 1/3 health. The bot clears 6 or more of 8 Hunts at each rank's green Power
  Rating (E 30, D 60, C 120) and none of 8 C Hunts at 60.
- **Awakening:** enemies at half health and damage, and a hint as each room locks (moving, dodging red, skills).
  The bot clears 8 of 8 with all stats at 2, in under a minute. The Gates tab offers it until your first run.
  Any clear drops gear, so it ends with a first gear drop.
- **Tower:** 5 to 7 floors (fights, then an elite floor and the Warden), each 8% tougher than the last. After each
  floor the run pauses and offers 3 of 8 buffs (damage, max HP and a heal, speed and dodge, energy, crit, armour
  break, shorter cooldowns, heal per kill), lasting only for that climb. On Nov 28 Master rejected between-room boons
  for normal gates; on Dec 24 Master chose the spec's buffs for the Tower only. Bot, always taking the first buff:
  E at 30 clears 5 of 8 in about 86 s, D at 60 and C at 120 clear 8 of 8 in about 57 s and 46 s.
- The board makes one gate a Hunt on about 70% of days and one a Tower on about half, never more than one of each,
  and always keeps a classic Gate.

## Left for later

- Hunt crafting parts and the guaranteed Legendary craft (spec §9).
- The Awakening's starting rank estimate, and offering it straight from the first workout's summary.
- Hunts are shorter than the spec's ~4 minutes for a skilled player (bot ~40-50 s, so roughly 2 minutes by hand).
