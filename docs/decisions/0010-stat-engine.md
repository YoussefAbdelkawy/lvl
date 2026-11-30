# 0010: Stat engine

## Compared
- **Fitocracy** (spec research): points per exercise from a fixed table. Users called it arbitrary ("17 points for one 15 lb squat,
  5 for 3 minutes of hard cycling"). The lesson: points must be relative to *you*, and published.
- **openGym**: no XP, but muscle volume from primary sets plus 0.4 × secondary sets (`muscles.js`), which is the body-map weighting reused here.
- **Habitica**: flat XP per task. Simple, but it rewards checking boxes, not training harder.
- **Strength Level / DOTS standards**: population tables. The right tool for Hunter Rank (Phase 3), not for daily XP.

## Picked
Spec section 7, in `core:stats/StatEngine.kt`, as pure functions over done sets plus daily activity:
- `e1RM = load × (1 + reps/30)`; `intensity = clamp(e1RM / best e1RM of the last 90 days, 0.5, 1.05)`. A first-ever set counts as 1.0.
  Unweighted sets use reps (or seconds) as their size.
- `effort = intensity² × √(min(reps, 15)/10) × 0.85^(hard sets beyond 6 for that muscle that day)`. XP per set is `effort × 10`.
- **Routing**: STRENGTH exercises: 1–5 reps → STR, 6 → half each, 7+ → VIT. Olympic, plyometric, sprint and sled work → AGI.
  Mobility, stretching and core-only → SENSE. Cardio minutes (the larger of logged and Health Connect for a day) and steps → STA,
  capped at 100 per day and weighted by average heart rate. Each week with 3+ training days → +40 SENSE.
- **Warm-ups give nothing.** "Did it as planned" earns 90% and never a PR bonus.
- **PR bonus** `200 × ln(new/old) / ln(1.025)`: +2.5% is 200 XP, whatever the weight.
- **Level** `floor(5 × (XP/100)^0.6)`. Hunter level uses the same curve over total XP / 5.
- **Body map**: each group gets its primary muscles' XP plus 0.4 × its secondary muscles' XP.
- **Calibration**: in your first 14 days every set counts at intensity 0.8, so sandbagging early sets gains nothing later.
- **Stats never go down.** "Current form" is the last 4 weeks of XP per stat against your best 4 weeks, shown as information only.

## Tuned with the year simulation (`YearSimulationTest`)
- The spec's linear reps term made a set of ten worth 3.3× a heavy triple. Every lifter drifted to VIT and a powerlifter
  came out weaker than a hypertrophy lifter. **√(reps/10)** keeps more reps worth more without that skew.
- Steps were worth 2.5 XP per 1,000, which gave a powerlifter who walks as much STA as their back-off volume gave VIT.
  **1 XP per 1,000 steps**.
- After a year: powerlifter **Ironbreaker** (STR 120), runner **Pathfinder** (STA 128), balanced **Vanguard** (all within 26–81).
  Every trained stat keeps rising in the second half of the year.

## Deferred
- The spec's population-standard floor against sandbagging needs per-exercise strength standards; the 14-day flat
  calibration covers the same abuse for now.
