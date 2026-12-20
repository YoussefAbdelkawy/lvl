# 0015: Base stats from health data

## Context

The owner connected a Fitbit through Health Connect and expected base stats from resting heart rate, HRV and sleep.
Decision 0013 only turned health data into small XP, so a hunter with a watch but few logged sets saw most stats at
0. Health Connect also only allows background reads with an extra permission, so the background sync often read
nothing. The owner then set the rule: **training assigns stats; health data is a supplement** that makes them fit
you better, used when it exists and ignored when it doesn't. He asked for published formulas, not one-to-one mappings,
and a way to see how each stat is calculated.

## Decision

Each stat with health data gets a base of at most 4 levels: a weighted blend of 0..1 scores. Where large reference
data exists, a score is your percentile against people of your age and sex; otherwise it follows the latest
dose-response research. Inputs need 7 days of readings in a 30-day window. The base is the best window in your history
(never down), is added as XP, stays out of Form, and never decides the build (named from training XP alone).

| Stat | Input (weight) | Scoring | Source |
|---|---|---|---|
| STA | VO2 max (0.6), estimated as 15.3 × HRmax ÷ resting HR, HRmax = 208 − 0.7 × age | Percentile of lab-measured treadmill VO2 max for your age and sex, through the 10th/50th/90th points | Uth et al. 2004; Tanaka et al. 2001; FRIEND 2022 (Kaminsky et al., Mayo Clin Proc 97:285) |
| | Daily steps (0.2) | 2,000 → 0, 7,000 → 0.85, 10,000 → 1 | Ding et al. 2025, Lancet Public Health, 57 studies: 7,000 steps had 47% lower mortality than 2,000, close to 10,000 |
| | Zone minutes (0.2), vigorous count double | 150 a week → 0.8, 300 → 1 | WHO 2020 guidelines |
| AGI | Vigorous minutes (1.0): cardio days with average HR ≥ resting + 60% of HR reserve | 75 a week → 0.8, 150 → 1 | WHO 2020; ACSM intensity bands |
| VIT | HRV RMSSD (1.0) | Percentile for age and sex, log-normal around the median (spread 0.5 ln units) | Tegegne et al. 2020, Eur J Prev Cardiol, 84,772 adults (Lifelines) |
| SENSE | Sleep regularity (0.6): night-to-night spread of sleep length | ±2 h → 0, ±30 min → 1 | Windred et al. 2024, Sleep: regularity predicted mortality better than duration |
| | Sleep duration (0.4) | 5 h → 0, 7–8 h → 1, 9 h → 0.6, 10 h → 0.3 | GeroScience 2025 meta-analysis, 79 cohorts: vs 7–8 h, under 7 h had 14% and 9 h+ 34% higher mortality |
| STR | none: no health reading measures strength | | |

- The Hunter tab shows each reading as a ring gauge ("Body readings"), from the latest 30 days.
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
- The HRV norms come from daytime resting ECGs; watches measure during sleep, which usually reads higher, so the HRV
  percentile likely runs a little generous. The breakdown says so.
- The FRIEND 2022 10th/50th/90th points were taken from a secondary summary of the paper's Table 3; worth checking
  against the paper itself.
- Resting heart rate is used through VO2 max rather than on its own (Zhang et al. 2016, CMAJ: about 9% higher
  all-cause mortality per 10 bpm), so it isn't counted twice.
- No schema change: the inputs are the columns added in 0013.
