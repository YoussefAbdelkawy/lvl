# 0007: Session logging

## Compared
- **openGym**: guided sessions with prefill from last time, a backup-exercise swap ("other kit first"), plate math per gym
  (a DP over the plate inventory), an auto warm-up ramp table by load (`warmup-ramp.js`).
- **Strong / Hevy** (closed, from `research-competitors.md`): a set row is weight × reps plus a checkbox. Users love the
  prefilled "previous" column and hate forms after a heavy set.
- **LiftLog**: big tap targets, rest timer starts on tick, no pop-ups.

## Picked
- **Row = values + checkbox**, prefilled from the same set last time (falling back to the plan). Ticking the box
  logs the set, starts rest, and checks for a PR. Two taps from Today: Start, then tick.
- **Tap the values** for steppers (weight by 2.5 kg / 2 kg dumbbells / 5 lb; reps by 1). Later sets of the same exercise
  that aren't done yet inherit the change (warm-ups only to warm-ups).
- A **weighted set with no weight at all** (first-ever session) opens the steppers on the first tick instead of logging an empty set.
- **PR** = estimated 1RM above the best earlier live set of that exercise. The first-ever set is a baseline, not a PR.
  It shows as a gold chip plus a long-press vibration. No pop-up.
- **Swap**: openGym's ordering (other equipment first, then muscle overlap). Weight comes from your own last time with
  the new exercise, else is converted with a per-equipment factor table. openGym doesn't convert, so the table is lvl's own and rough by design.
- **Plates**: openGym's standard plate sets, greedy per side (exact for standard sets). No per-gym inventory yet.
- **Warm-ups**: openGym's ramp table, rounded down to the plate step, never under the bar or at the work weight.
- **Supersets**: no rest between exercises of a group; rest starts after the last one.
- **Crash safety**: every tap is a Room write. The rest end time is stored on the workout, and an open workout reopens on launch at its first unfinished exercise.
