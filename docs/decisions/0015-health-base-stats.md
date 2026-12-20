# 0015: Base stats from health data

## Context

The owner connected a Fitbit through Health Connect and expected base stats from resting heart rate, HRV and sleep.
Decision 0013 only turned health data into small XP, so a hunter with a watch but few logged sets saw most stats at
0. Health Connect also only allows background reads with an extra permission, so the background sync often read
nothing. The owner then set the rule: **training assigns stats; health data is a supplement** that makes them fit
you better, used when it exists and ignored when it doesn't. He asked for published formulas, not one-to-one mappings,
and a way to see how each stat is calculated.

## Decision

Each stat with health data gets a base of at most 4 levels: a weighted blend of 0..1 scores. Inputs need 7 days of
readings in a 30-day window. The base is the best window in your history (never down), is added as XP, stays out of
Form, and never decides the build (named from training XP alone).

| Stat | Inputs (weight) | Source |
|---|---|---|
| STA | Estimated VO2 max (0.6): 15.3 × HRmax ÷ resting HR, HRmax = 208 − 0.7 × age, scored through Fitbit's age and sex categories (top of Poor = 0.2 … Excellent = 1.0) | Uth et al. 2004 (Eur J Appl Physiol); Tanaka et al. 2001; Fitbit Cardio Fitness Score table |
| | Daily steps (0.2): 2,000 → 0, 9,000 → 1 (7,000 at 60+) | Paluch et al. 2022 (Lancet Public Health): benefit levels off at 8–10k under 60, 6–8k at 60+ |
| | Zone minutes (0.2): cardio minutes, doubled on vigorous days, against 150 a week | AHA guideline; Fitbit Active Zone Minutes |
| AGI | Vigorous minutes (1.0) against 75 a week; a cardio day is vigorous when its average HR ≥ resting + 60% of HR reserve | AHA; ACSM intensity bands (Karvonen) |
| VIT | HRV RMSSD (1.0), log scale, 19 ms → 0, 75 ms → 1 | Nunan et al. 2010 short-term normal range |
| SENSE | Sleep regularity (0.6): night-to-night spread ±2 h → 0, ±30 min → 1 | Windred et al. 2024 (Sleep): regularity predicts mortality better than duration |
| | Sleep duration (0.4): 5 h → 0, 7 h+ → 1 | AASM/SRS consensus: 7 h or more for adults |
| STR | none: no health reading measures strength | |

- Age and sex are optional, in Settings ("About you"). Without age, 30 is assumed; without sex, the category averages
  the two tables. The breakdown says so.
- Tapping or holding a stat (Home or Hunter tab) opens its breakdown: training level and XP, health base XP, and each
  input with its reading, score, weight, levels added and source.
- Health Connect is read each time the app comes to the front (at most every 10 minutes), as well as by the
  background worker.

## Limits

- Uth's formula was validated on trained men (about ±8% with age-predicted HRmax). Fitbit and Pixel only measure VO2
  max from GPS runs; reading Health Connect's VO2 max record would need a new permission and is a follow-up.
- Sleep regularity uses the spread of nightly sleep length, a proxy for the Sleep Regularity Index, which needs
  minute-by-minute data.
- No schema change: the inputs are the columns added in 0013.
