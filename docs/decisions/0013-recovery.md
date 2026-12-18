# 0013: Recovery from sleep, HRV and resting heart rate

## Context

The owner asked for stats that use Fitbit health data (HRV, sleep and the like) and for buffs and debuffs: good sleep
as a buff, bad sleep or an HRV drop as a debuff. The design rules stay: no punishment, stats never go down, and the
app works without a watch.

## What others do

- **openreadiness** and **ROCO** (open source readiness scores): compare today's HRV with the person's own rolling
  baseline rather than a population norm. A single number like "60 ms" means nothing across people.
- **Unwind** (open source, reads Health Connect): reads sleep sessions, resting heart rate and HRV, and shows them as
  plain facts next to the score. Missing data shows as missing, not as zero.
- HRV-guided training studies (Plews, Kiviniemi) use the natural log of RMSSD against a 7 to 30 day baseline. A change
  under about half a standard deviation is noise; more than one standard deviation below normal is a real dip.
- Whoop, Oura and Garmin (closed) sell a 0 to 100 "readiness" score. It is opaque and people argue with it, so lvl
  shows the cause instead of a score.

## Decision

- **Inputs** (all optional): minutes asleep (awake stages removed), daily average HRV (RMSSD) and daily lowest resting
  heart rate, read from Health Connect for the last 30 days.
- **HRV**: ln(RMSSD) compared with the last 30 days (at least 7 readings), as a z-score with a small floor on the
  spread so a very steady baseline doesn't make every wobble look huge.
- **Daily effects** (today only, shown on Home and the Hunter screen with their cause and advice):
  - Well Rested: 7.5 h or more asleep. All stats +5% in the Gates.
  - Primed: HRV at least 0.5 SD above normal, and no short night. STR and AGI +10%.
  - Fatigued: under 6 h asleep. AGI and SENSE −10%. Suggests a lighter session.
  - Strained: HRV 1 SD or more below normal, or resting HR 5 bpm or more above normal. STR and STA −10%. Suggests an
    easy day.
- **XP**: 7 h or more of sleep gives SENSE +3, HRV at or above normal gives SENSE +2. Resting HR falling compared with
  the previous 4 weeks gives STA XP (10 per bpm, capped at 30 a week).
- **No punishment**: debuffs only change today's stats in the Gates and add advice. They never remove XP and never
  lower a level. Without health data nothing appears and nothing is lost.

## Consequences

- Room schema 5 adds three nullable columns to `activity_day`. Old rows keep working.
- Three new Health Connect read permissions. The privacy policy and Data safety drafts list them.
- The Gates (Phase 2) read `HunterState.recovery.multipliers` when they start a run.
