# 0020: Game feel and audio, made in code

Status: accepted, 2026-12-24 (Phase 2, M3).

## Context

M3 is look and feel: hit flashes, screen shake, telegraphs, sound effects and music. On Dec 21 Master chose
"free only for now": no AI image generation and no paid sound. The free packs in the survey (Ninja Adventure,
Kenney, OpenGameArt, game-icons.net) can't be downloaded from the build sandbox, and a bright pixel pack would
fight the dark System look anyway.

## Decision

- **Audio is synthesized** by `tools/audio/make_audio.py` (numpy and ffmpeg, fixed seed, reproducible): 16 short
  effects (hit, crit, dodge, perfect dodge, skill, heavy skill, enemy warning, impact, hurt, enemy death, doors
  locking, room cleared, portal, Tower buff, victory, defeat) and two loops (Gate: A minor, 96 bpm; boss: D minor,
  132 bpm). That's about 450 KB of OGG, all ours under the AGPL, so no credits are needed.
- **`GateAudio`** plays them. The same sound plays at most once every 40 ms, hits get a small random pitch, and
  music switches to the boss loop when the boss room locks. **Settings → Gate sound** has switches for effects and
  music, and they reach the game through `RunConfig`.
- **Game feel** in `GateGame` and `GateRun`:
  - Enemies flash white for 0.08 s when hit.
  - Dead enemies burst into shards.
  - Short hit-stops: 0.04 s on a crit, 0.05 s on a kill and 0.18 s on a boss kill, with a big shake.
  - Every enemy slam or blast shakes the screen a little.
  - Dashing leaves after-images.
  - A warning sound plays the moment any enemy starts winding up.

## Left for later

- Skill and gear icons (game-icons.net, CC BY 3.0): the sandbox can fetch the SVGs from GitHub but can't render SVG
  yet, so buttons still show short names.
- Character art, which was revisited later per the Dec 21 decision.
- Sprites, KTX assets and LDtk room drawing: not needed while everything is drawn in code.
