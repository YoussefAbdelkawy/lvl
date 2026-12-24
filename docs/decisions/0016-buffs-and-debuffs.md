# 0016: Twelve more buffs and debuffs

Status: accepted, 2026-12-24. Builds on 0013 (recovery).

## Context

On 2026-12-21 Master approved the loot, gear, Essence and buffs proposal
(https://claude.ai/artifact/FmWGt5LutPSEFq5JCQWKzF). It keeps all 12 new today-only effects. The rules from 0013
still hold: effects change Gate stats only, each shows its cause and one line of advice, and none costs XP.

## Decision

- All effects live in `core:stats/Recovery.kt` as pure functions of Health Connect days, logged sets and a small
  `DayContext` (training days a week, the last workout's end time and stats, PR days, STA level).
- New buffs:
  - Post-Workout Surge: +10% to the stats the last workout trained, for 3 h. `HunterRepository` re-checks every
    5 minutes so it ends on time.
  - PR Glow: STR +10% on a PR day.
  - On a Roll: all +5% when this week's training days cover the planned sessions due so far, with at least 2.
  - Comeback: all +10% for 3 days from the first workout after 7+ days off.
  - Active Day: STA and AGI +5% when steps are 30% above the 30-day average.
  - Steady Clock: SENSE +5% when bedtime was within 30 min of the usual (median) on 5 of the last 7 nights.
  - Deep Sleeper: SENSE and VIT +5% when the deep + REM share of sleep is above your normal.
- New debuffs:
  - Restless Night: SENSE -5% for enough hours but 30% (and 10 min) more time awake than usual.
  - Night Owl: AGI -5% for a bedtime 2 h later than usual.
  - Overreached: VIT -5% when the last 7 days' sets are 40% above the 4 weeks before, or one body group had 6+ sets
    yesterday and today.
  - Desk Day: STA -5% when yesterday's steps were under 30% of average.
  - Under the Weather: all -10% when resting HR is up 8+ bpm and HRV is 1.5 SD down together. It replaces Strained
    and covers that week's streak for free.
- Stacking: buffs add up to at most +20% per stat, debuffs to at most -15%. Every 10 STA levels shrinks debuffs by
  10%, down to half at most.
- No watch, no debuffs: missing data never fires an effect, and zero steps counts as missing.
- A PR also gives 1 Essence, at most 2 a day.

## Consequences

- Room schema 6 adds three nullable columns to `activity_day`: `bedtimeMinute` (minutes after noon, so midnight
  never splits a night), `awakeMinutes` and `deepRemMinutes`. They come from the same Health Connect sleep sessions,
  so no new permission is needed. Old rows keep working.
- Bedtime and stages come from the night's longest session, so a nap never moves your bedtime.
