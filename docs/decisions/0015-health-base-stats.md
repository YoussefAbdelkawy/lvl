# 0015: Base stats from health data

## Context

The owner connected a Fitbit through Health Connect and expected base stats from resting heart rate, HRV and sleep.
Decision 0013 only turned health data into small XP (SENSE +3 for a good night, +2 for HRV at or above normal), so a
hunter with a watch but few logged sets saw most stats at 0. Health Connect also only allows background reads with an
extra permission, so the six-hourly background sync often read nothing.

## Decision

- **Base stats**: a starting level per stat from the last 30 days of health data, added to that stat as XP
  (`HealthBase` in `core:stats`). Each metric needs 7 days of readings first.
  - STA: resting heart rate (80 bpm → 0, 45 bpm → 10, median of the window) plus average steps (2,000 → 0,
    12,000 → 4).
  - VIT: HRV RMSSD on a log scale (15 ms → 0, 100 ms → 10, median).
  - SENSE: average sleep (5 h → 0, 8 h → 6) plus regularity (night-to-night spread 2 h → 0, 30 min → 3).
  - AGI: weekly cardio minutes (150 → 4, 300 → 6, after the WHO guidelines).
  - STR: none. No health reading measures strength; logged sets do.
- These bands are absolute on purpose: a base is "where your body already is". Everything after it still grows from
  your own baseline, as the spec says.
- **Never down**: the base is the best 30-day window in your history (checked weekly and today), so a bad month never
  takes a level away. It stays out of Form, which tracks recent training only.
- The Hunter screen shows each base and the reading behind it ("Base Lv 7 · Resting heart rate 58 bpm").
- **Sync in the foreground**: the app reads Health Connect each time it comes to the front (at most every 10 minutes),
  as well as the existing background worker.

## Consequences

- A watch-only hunter with resting HR 60, HRV 40 ms, 7 h sleep and 7,000 steps starts around STA 11, SENSE 9, VIT 5,
  Hunter level 6. Logging training adds on top.
- No new permissions and no schema change: the inputs are the columns added in 0013.
