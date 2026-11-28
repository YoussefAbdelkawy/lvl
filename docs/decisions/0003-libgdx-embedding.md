# 0003: Embedding libGDX

## Compared
- **libGDX's own project generator (gdx-liftoff)**: an `android` launcher module with an `AndroidApplication` activity and a `copyAndroidNatives` Groovy task that unzips `gdx-platform` native jars into `libs/<abi>`.
- **Fragment embedding** (`AndroidFragmentApplication`): libGDX inside a Compose screen. More moving parts (a FragmentActivity host and callbacks), and combat is full-screen anyway.
- **Unciv** (yairm210/Unciv, the largest open-source libGDX Android game): same launcher-activity pattern.

## Picked
A full-screen `GameActivity extends AndroidApplication` in its own `game` module, reached only through an
`ActivityResultContract<RunConfig, RunResult>` (`RunContract`). The app never touches libGDX types.

- Natives are unpacked by a small typed task and added through AGP's variant API
  (`sources.jniLibs.addGeneratedSourceDirectory`), so nothing generated lands in the source tree.
- Back press or any non-OK result maps to `RunResult(cleared = false)`, matching the spec's death rule.
- Config and result travel as Intent extras (primitives only), so the contract survives process death.
