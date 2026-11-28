# 0001: Module layout, build setup and dependency injection

## Compared
- **Now in Android** (android/nowinandroid): `build-logic` convention plugins, `core:*` and `feature:*` modules, Hilt, version catalog.
- **openGym** (DuarteSantos8/openGym): a single web app (Svelte + Capacitor). Not a model for an Android module graph.
- **Flex** (brandonp2412/Flex): a single Flutter package.

## Picked
Now in Android's shape, trimmed down: the suggested modules, plus four small convention plugins
(`lvl.android.application`, `lvl.android.library`, `lvl.android.feature`, `lvl.jvm.library`) so each
module's build file stays a few lines.

- `core:model` and `core:stats` are plain Kotlin/JVM modules, so the stat engine has no Android dependency.
- **Hilt** for DI, as decided. It works with AGP 9's built-in Kotlin through KSP.
- Plain string routes for Navigation Compose: a handful of routes doesn't justify the serialization plugin in every feature module.
- `compileSdk` 37.2, because the current AndroidX releases (Compose BOM 2026.11.01, hilt-navigation-compose 1.4.0) require it. `targetSdk` stays 36, `minSdk` 26 (Health Connect's minimum).
- Google's mirror of Maven Central is listed before Central: Central answers HTTP 429 to shared IPs.
