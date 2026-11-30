Sample exports used by `WorkoutImportTest`. The row shapes come from openGym's importer tests
(`frontend/src/lib/import-csv*.test.js`, AGPL-3.0), which were taken from real Strong and Hevy exports.

- `strong.csv`: Strong's older comma-separated export (weights in the app's unit, distance in km or miles).
- `strong-semicolon.csv`: Strong's newer export: `;`-separated, units in the header, W/D/F markers and "Rest Timer" / "Note" rows.
- `hevy.csv`: Hevy, kg, with set types and a superset.
- `hevy-fr.csv`: Hevy with French month names in the dates.
