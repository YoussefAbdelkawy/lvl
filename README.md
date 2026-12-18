# lvl

> **License:** lvl is free software under the **GNU Affero General Public License v3.0** (AGPL-3.0).
> See [LICENSE](LICENSE). Third-party credits (openGym, MuscleMap, fonts, libGDX) are in [NOTICE.md](NOTICE.md).

An offline Android gym tracker with an RPG layer: real workouts level up your hunter's stats.
This is **Phase 1, "Hunter's Log"**: the tracker, stat engine, body map, quests and Results screen.
Dungeon runs come in Phase 2.

- No account, no server, no analytics, no ads. Health data never leaves the phone.
- Kilograms and pounds everywhere.
- Stats never go down. Streaks are weekly, with rest tokens. No guilt notifications.

## Build and run

Requirements: JDK 17 or newer (21 recommended), the Android SDK with platform `android-37.2`.

```bash
./gradlew assembleDebug          # debug APK in app/build/outputs/apk/debug/
./gradlew installDebug           # install on a connected phone or emulator
./gradlew testDebugUnitTest      # unit + Robolectric UI tests
./gradlew lintDebug              # lint
```

Set `sdk.dir` in `local.properties` (or `ANDROID_HOME`) to your SDK.

### Release build

```bash
cp keystore.properties.example keystore.properties   # then fill it in (it's git-ignored)
./gradlew assembleRelease        # signed APK in app/build/outputs/apk/release/
./gradlew bundleRelease          # AAB for Google Play
```

Without `keystore.properties` the release build still works and comes out unsigned. CI builds it on every PR.

## What's in Phase 1

- **Today:** the next workout, the daily quest, weekly quests to pick from, Essence, and a welcome-back card after time away.
- **Train:** routines and starter splits, the exercise library, history, records, body measurements, and import/export.
- **Session:** one-tap set logging, plate math, the rest timer, and "Already did it as planned" on Today.
- **Results:** stat gains, level-ups, finished quests and Essence after each workout. The first one is your Awakening.
- **Hunter:** the body map, your stats and rank, build and form.
- **Onboarding:** under two minutes on a fresh install. **Settings:** units, rest, training days, reminder, Focus mode, delete all data.

Privacy policy and Play Data safety drafts are in [docs/store](docs/store).

## Project layout

| Module | What lives there |
|---|---|
| `app` | Activity, navigation between tabs |
| `core:model` | Plain Kotlin data types shared by everything |
| `core:stats` | Every stat formula, pure Kotlin, fully unit tested |
| `core:data` | Room database, the append-only event log, repositories |
| `core:designsystem` | "Style A" theme, fonts, shared components |
| `core:health` | Health Connect reads |
| `feature:*` | One module per screen area (today, train, session, hunter, onboarding, settings) |
| `game` | The libGDX activity (Phase 2 combat; a wiring check for now) |

Design docs are in [docs/design](docs/design), decisions in [docs/decisions](docs/decisions).
