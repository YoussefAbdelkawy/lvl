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

- `:game:core` has no libGDX or Android types, so balance simulations (spec: "no build dominates") can run in
  plain JUnit later. The `game` module renders it.
- Templates are ASCII in code for now. M3 moves them to LDtk (MIT) JSON so rooms can be drawn visually.
- Library plan (details in docs/design/phase2-open-source-survey.md): gdx-ai for pathfinding and steering in M2;
  KTX, shapedrawer and a texture atlas with the first art in M3. No ECS yet: a run has about 40 entities, and
  Fleks (MIT) is the pick if that changes.
- JVM modules now alias `testDebugUnitTest` to `test`, because CI only runs `testDebugUnitTest` and was silently
  skipping the plain Kotlin modules' tests.
