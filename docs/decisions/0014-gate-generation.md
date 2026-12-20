# 0014: Gate generation and Phase 2 libraries

## Compared
- **SquidSquad** (Apache-2.0): mature cave, maze and room-and-corridor generators for grid roguelikes. Its output is
  organic and unordered; our spec wants hand-built rooms in a fixed beat order (entrance → fight → choice → fight →
  elite → boss).
- **Shattered Pixel Dungeon** (GPL-3.0): room classes plus loop/branch builders. The closest design, but tied to its
  turn-based engine.
- **Spelunky / Isaac pattern** (no code, well documented): a coarse grid walk with a hand-made template per cell.

## Picked
Our own small generator in a plain JVM module, `:game:core`, following the Spelunky/Isaac pattern:
a seeded self-avoiding walk of six cells, a random template per beat, 3-wide corridors with door tiles, walls
around every walkable tile. It is about 150 lines, deterministic per seed, and unit-tested without Android.

- `:game:core` has no Android types and no rendering, so balance simulations (spec: "no build dominates") run in
  plain JUnit. From M2 it uses libGDX's collections and gdx-ai's A* (plain Java, no natives). The `game` module
  renders it.
- Templates are ASCII in code for now. M3 moves them to LDtk (MIT) JSON so rooms can be drawn visually.
- Library plan (details in docs/design/phase2-open-source-survey.md): gdx-ai for pathfinding and steering in M2;
  KTX, shapedrawer and a texture atlas with the first art in M3. No ECS yet: a run has about 40 entities, and
  Fleks (MIT) is the pick if that changes.
- JVM modules now alias `testDebugUnitTest` to `test`, because CI only runs `testDebugUnitTest` and was silently
  skipping the plain Kotlin modules' tests.

## M2 update (combat)
- `GateRun` holds the whole run as rules: hunter, enemies, room locking, the shrine, the portal, death. The libGDX
  screen only feeds input and draws, so a bot can play gates in tests.
- Numbers come from the chosen demo (`derive`, enemy timings), converted at about 30 px per tile.
- Enemies walk straight when the line is clear and otherwise follow gdx-ai `IndexedAStarPathFinder` on the tile
  grid (8-way, no corner cutting), re-planning every 0.4 s.
- E rank: normal enemies at demo health, the Warden at 45%, enemy damage at 50%, one elite Brute instead of two.
  Bot results are in `GateRunTest`.
