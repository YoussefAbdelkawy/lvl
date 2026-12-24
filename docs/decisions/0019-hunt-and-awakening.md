# 0019: The Hunt format and the Awakening

Status: accepted, 2026-12-24 (Phase 2, M7 part 1). Tower follows once its between-floor choice is decided.

## Context

Spec §8 formats: **Hunt** (one big monster, ~4 min). Spec "First session": the first workout ends with the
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
- The board makes one gate a Hunt on about 70% of days, never more than one.

## Left for later

- Hunt crafting parts and the guaranteed Legendary craft (spec §9).
- The Awakening's starting rank estimate, and offering it straight from the first workout's summary.
- Hunts are shorter than the spec's ~4 minutes for a skilled player (bot ~40-50 s, so roughly 2 minutes by hand).
