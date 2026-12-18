# 0011: Quests

## Compared
- **bati** (Guiforge/bati, a dark-fantasy fitness RPG, offline on SQLite): suggests quests for muscles that are behind.
  It looks at the last 30 days, counts work per muscle, calls a muscle "behind" when it is below average, and says
  nothing until there are enough sessions (`MIN_BALANCE_SESSIONS`). Its quests are a fixed catalogue matched to those muscles.
- **Habitica**: dailies and to-dos the user writes. Flexible, but nothing comes from the training itself, and a missed
  daily costs HP, which the spec rules out (no punishment).
- **Duolingo**: one daily and a few weekly quests with a progress bar and a reward you collect. The reference for the
  feel: short, always visible, never a penalty for missing one.
- **Solo Leveling–style trackers on GitHub** (several "the System" apps): a fixed daily list (push-ups, sit-ups, run)
  with a penalty zone. A fixed list ignores the user's own plan, and the penalty is exactly what we don't do.

## Picked
`core:stats/Quests.kt`, pure functions over the same `SetRecord`s and Health Connect days as the stat engine:
- **Daily (1):** on a training day, "one more rep" on last time's top set of the first planned exercise with history;
  with no history, "show up". On a rest day, 6,000 steps or 10 minutes of mobility, alternating (mobility only when
  Health Connect has never sent data). Training on a rest day turns it into a training quest.
- **Weekly (pick 2 of 4):** the pool is built from the user's own data. Body groups "behind" use bati's rule, tuned to
  the body map: the last 30 days before the week, below 60% of the most-trained group, and only after 4 training days.
  The rest of the pool: train on your planned number of days, 60 cardio minutes, 8,000 steps on 4 days (with Health
  Connect only), mobility or core on 2 days. The first gap quest leads; a reroll reshuffles the pool.
- **Deterministic:** the same history, day and choices give the same quests and the same ids, so only the user's picks,
  rerolls, skips and claims need storing (as events, see the data PR).
- **"Did it as planned"** earns full quest credit, as the spec says: logging the planned day completes its daily quest.
- **Rewards:** 1 Essence per daily quest, 2 per weekly quest, collected with a claim. Nothing is lost for a missed quest.
- **Return of the Hunter:** after 10+ days away, the next 2 training days earn 25% more stat XP (`StatEngine.comebackDays`).
