# 0002: Health Connect reads

## Compared
- **android/health-samples** (Google's official Health Connect sample): `HealthConnectClient`, a permission contract, a rationale activity plus the Android 14 `VIEW_PERMISSION_USAGE` alias, and `aggregate` for steps.
- **openGym** (DuarteSantos8/openGym): reads and writes Health Connect through a Capacitor plugin from JavaScript. Two-way sync. Its logic doesn't port to Kotlin, but it confirms which record types lifters care about.
- **Flex** (brandonp2412/Flex): Flutter `health` package, which is a wrapper over the same client.

## Picked
The official sample's pattern, read-only:
- Steps use `aggregateGroupByPeriod`, not raw records. Aggregation dedupes a phone and a watch counting the same steps, which matters for Fitbit users whose phone also counts.
- Sessions and heart rate are read raw, with paging, from **all data origins**. Fitbit writes into Health Connect under its own package, so it appears with no special handling. The debug screen lists the source package names so a Fitbit sync can be confirmed by eye.
- Read-only for Phase 1. Writing lvl workouts back into Health Connect is a later feature.
- The rationale screen (`PrivacyActivity`) is required: without it Health Connect silently refuses to show the permission dialog.
