# 0009: Import, export and backup

## Compared
- **openGym** (`import-csv.js`, `import-hevy.js`): one importer that finds columns by header name, so each app is just
  a few header aliases. It knows Strong's older and newer layouts, Set Order markers, Hevy's set types and localised
  month names, and matches names with an alias table, then exact, then word overlap. Export is CSV plus a JSON dump.
- **LiftLog**: a full backup as one protobuf file, shared through the system sheet.
- **Strong / Hevy** themselves: CSV out only; neither imports the other's file.

## Picked
- **Import**: openGym's approach, ported to Kotlin and kept to what Phase 1 needs (Strong and Hevy):
  header-driven columns, `;` or `,` read off the header line, Strong's W/D/F markers ("Rest Timer" and "Note" rows dropped),
  Hevy's warmup/dropset/failure, and dates in English, French, Spanish, Portuguese, German, Dutch and Italian.
  Weights use the header's unit; when the header has none (older Strong files), the user's unit is assumed and the screen says so.
- **Matching**: alias table → exact name → "Bench Press (Barbell)" flipped to "barbell bench press" → the shortest
  catalogue name containing every word. Anything else becomes a custom exercise with that name. No guessing.
- **Repeat imports** add nothing: each workout's id is a name-based UUID of source, start time and name.
- Imports are written as events with source IMPORT. They are the baseline for records (and later stats) but never show as PRs.
- **Export**: a flat CSV, one row per set, in kilograms.
- **Backup**: one JSON file with the raw event log, routines, custom exercises and settings. **Restore** parses and checks
  the whole file first (app name, version), then replaces everything in one transaction and rebuilds the derived tables
  from the log. A bad file changes nothing.
- Files go through the system picker (Storage Access Framework), so the app needs no storage permission and nothing
  leaves the phone unless the user saves it somewhere.
