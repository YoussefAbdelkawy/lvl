# Phase 2 (Gates): open-source survey

Checked 2026-12-18. lvl is AGPL-3.0, so anything we copy must be compatible: MIT, BSD, Apache-2.0, CC0,
CC-BY (with credit), MPL-2.0 (file-level) and GPL-3.0 (allowed to combine with AGPL-3.0 under GPLv3 section 13)
are fine. "No licence" means all rights reserved: we can read it, not copy it.

Stars and last-push dates are from the GitHub search API on the date above.

## 1. Engine and libraries (code we depend on)

| Repo | Licence | Stars | What it gives us | Decision |
|---|---|---|---|---|
| [libgdx/libgdx](https://github.com/libgdx/libgdx) | Apache-2.0 | 25.6k | Rendering, input, audio, cameras, viewports, particles, Tiled loader | **Already in use** (1.14.2) |
| [libgdx/gdx-ai](https://github.com/libgdx/gdx-ai) | Apache-2.0 | 1.3k | A* pathfinding on a graph, steering (seek, flee, separation), behaviour trees, state machines | **Adopt in M2** for enemy chasing, swarm separation and boss phases |
| [libktx/ktx](https://github.com/libktx/ktx) | CC0-1.0 | 1.5k | Kotlin extensions: `use {}` batches, assets with coroutines, math operators, scene2d DSL | **Adopt when we add sprites (M3)**: `ktx-assets-async`, `ktx-graphics`, `ktx-math` |
| [Quillraven/Fleks](https://github.com/Quillraven/Fleks) | MIT | 275 | Kotlin entity-component-system, actively maintained (Dec 2026) | **Not yet.** A run has ~40 entities; plain Kotlin classes are simpler. Revisit if Tower floors or Survival waves get heavy |
| [libgdx/ashley](https://github.com/libgdx/ashley), [junkdog/artemis-odb](https://github.com/junkdog/artemis-odb) | Apache-2.0, BSD-2 | 925, 835 | Java ECS | Skip: unmaintained since 2023, and Fleks is the Kotlin choice if we need one |
| [earlygrey/shapedrawer](https://github.com/earlygrey/shapedrawer) | MIT | 203 | Lines, arcs and polygons drawn in the same SpriteBatch as sprites | **Adopt in M3** for telegraphs (slam rings, dash lines) without switching renderers |
| [tommyettinger/textratypist](https://github.com/tommyettinger/textratypist) | Apache-2.0 | 141 | Typing and glowing text effects | Maybe, for System messages ("[ SYSTEM ] GATE CLEARED") |
| [kotcrab/vis-ui](https://github.com/kotcrab/vis-ui) | Apache-2.0 | 773 | scene2d UI widgets | Skip: in-run HUD is tiny; menus live in Compose |
| [libgdx/box2dlights](https://github.com/libgdx/box2dlights) | Apache-2.0 | 265 | 2D lights and shadows | Maybe in polish (dark gates with a glow around the hunter). Needs Box2D |
| [rockbite/talos](https://github.com/rockbite/talos) | Apache-2.0 | 465 | Node-based VFX editor and runtime | Later, for skill effects. libGDX's own particle editor first |
| [libgdx/gdx-liftoff](https://github.com/libgdx/gdx-liftoff) | Apache-2.0 | 695 | Project generator | Reference only (we embed libGDX by hand, see ADR 0003) |
| [yellowstonegames/SquidSquad](https://github.com/yellowstonegames/SquidSquad) | Apache-2.0 | 56 | Cave, maze and room-and-corridor generators, field of view, noise | **Fallback** for cave biomes. Our spec wants hand-built rooms in a fixed beat order, which is a small generator of our own (below) |

## 2. Games to learn from (read the code, copy only where licence allows)

| Repo | Licence | Stars | Why look |
|---|---|---|---|
| [00-Evan/shattered-pixel-dungeon](https://github.com/00-Evan/shattered-pixel-dungeon) | GPL-3.0 | 7.0k | The best open-source Android dungeon game. Its `levels/builders` (loop and branch builders) and `levels/rooms` (room classes with size rules and door placement) are the closest match to our "hand-built rooms stitched by rules". GPL-3.0 can be combined with our AGPL code if we port anything; we'd credit it in NOTICE.md |
| [yairm210/Unciv](https://github.com/yairm210/Unciv) | MPL-2.0 | 11.7k | Largest libGDX Android app in Kotlin. Already used for ADR 0003 (activity embedding). Good patterns for asset loading and Android lifecycle |
| [Anuken/Mindustry](https://github.com/Anuken/Mindustry) | GPL-3.0 | 30k | Mobile touch controls and performance tricks on low-end phones (it uses its own fork of libGDX, Arc) |
| [collinsmith/riiablo](https://github.com/collinsmith/riiablo) | Apache-2.0 | 1.1k | An action RPG in libGDX: loot tables with rarity tiers and affixes, isometric camera |
| [Quillraven/Quilly-s-Adventure](https://github.com/Quillraven/Quilly-s-Adventure) | MIT | 102 | Small Kotlin + KTX + Ashley action game: shows how the KTX pieces fit together |
| [Quillraven/MysticWoods](https://github.com/Quillraven/MysticWoods) | **none** | 59 | Kotlin + KTX + Fleks + gdx-ai top-down RPG tutorial. Great to read; we can't copy it |
| [MovingBlocks/DestinationSol](https://github.com/MovingBlocks/DestinationSol) | Apache-2.0 | 352 | Real-time arcade combat in libGDX on Android |
| [redpangilinan/dungeon-crawler-rpg-od](https://github.com/redpangilinan/dungeon-crawler-rpg-od) | GPL-3.0 | 222 | Diablo-style loot rolls in a small codebase, a useful reference for gear % stats |

## 3. Design references (ideas, no code)

- [Roobyx/awesome-game-design](https://github.com/Roobyx/awesome-game-design) (CC-BY-4.0) and
  [bytecauldron/awesome-level-design](https://github.com/bytecauldron/awesome-level-design) (CC0): reading lists.
- [rafaskb/awesome-libgdx](https://github.com/rafaskb/awesome-libgdx) (CC0): the index of libGDX libraries we checked above.
- [ellisonleao/magictools](https://github.com/ellisonleao/magictools) (MIT): tools list.
- Ability systems: the Unity ports of Unreal's Gameplay Ability System
  ([sjai013/unity-gameplay-ability-system](https://github.com/sjai013/unity-gameplay-ability-system), MIT) show the
  pattern we want in small form: an ability = cost + cooldown + targeting + list of effects, and effects read the
  hunter's stats. We write a tiny Kotlin version rather than port C#.
- Room-template generation: Spelunky's 4×4 room grid and Isaac's room pool are the well-documented versions of
  "hand-made chunks, random arrangement". Our generator follows that.

## 4. Art, sound and tools

| Source | Licence | What | Fit |
|---|---|---|---|
| [Ninja Adventure](https://pixel-boy.itch.io/ninja-adventure-asset-pack) (pixel-boy) | CC0 | 16×16: 50+ characters, 30+ monsters, 9 bosses, tilesets, 30+ VFX, 100+ SFX, 37 music tracks, UI | The most complete single pack. Bright and cute, so it fights the dark System look. Best for **SFX and music** |
| [0x72 Dungeon Tileset II](https://0x72.itch.io/dungeontileset-ii) | CC0 (stated by the author on itch; re-check the page before shipping) | 16×16 dark dungeon tiles, heroes, monsters with idle/run frames | **Best fit for gate visuals** in pixel form |
| [Kenney](https://kenney.nl/assets/roguelike-caves-dungeons) (Tiny Dungeon, Micro Roguelike, 1-Bit Pack) | CC0 | Clean, consistent tiles and characters | Good backup; very consistent across packs |
| [game-icons.net](https://game-icons.net/about.html) | CC BY 3.0 | ~5,000 monochrome SVG icons (skills, gear, buffs) | **Adopt for skill and gear icons**: tint cyan, matches the System UI. Needs a credit line |
| [TMHSDigital/Free-Game-Dev-Assets](https://github.com/TMHSDigital/Free-Game-Dev-Assets) | CC0 | Curated, licence-checked catalogue | Where to look next |
| [deepnight/ldtk](https://github.com/deepnight/ldtk) | MIT | Level editor with JSON export | **Adopt for room chunks in M3**: draw rooms visually, export JSON, our generator stitches them |
| [mapeditor/tiled](https://github.com/mapeditor/tiled) | GPL-2.0 (editor), maps are ours | Level editor; libGDX loads `.tmx` natively | Alternative to LDtk |
| [crashinvaders/gdx-texture-packer-gui](https://github.com/crashinvaders/gdx-texture-packer-gui) | Apache-2.0 | Packs sprites into atlases | Adopt with the first sprites |

Style note: the chosen look is a dark System UI with 2D illustrated characters. Milestone 1 keeps the demo's
glowing vector shapes, which already match that look and need no art. Pixel packs are a cheap way to test feel;
the spec's long-term plan is one coherent commissioned pack.

## 5. What Milestone 1 uses

Nothing new to download. M1 is our own seeded room generator (pattern from Spelunky/Isaac/Shattered Pixel Dungeon,
code written fresh) drawn with libGDX shapes in the System palette. gdx-ai, KTX, shapedrawer, LDtk rooms and an art
pack come in later milestones, in the order in [phase2-plan.md](../phase2-plan.md).
