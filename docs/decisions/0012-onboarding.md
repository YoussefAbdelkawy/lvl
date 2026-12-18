# 0012: First-run onboarding

## Context

Spec section on the first session: onboarding takes under 2 minutes (goal, days, experience, units, then import or a
starter split), and the first workout ends with the Awakening. Until now a fresh install dropped straight into Today
with no routine and kilograms assumed.

## What others do

- **Liftosaur** (open source, astashov/liftosaur): a single first screen, then straight into picking a program. The
  program picker is the onboarding. It asks nothing it can't use right away.
- **Strong / Hevy** (closed, studied in `docs/design/research-competitors.md`): a few questions (units, goal), then an
  empty home with "start empty workout" or a template. Import is buried in settings, which is where switchers get lost.
- Generic fitness apps found on GitHub (FitTrack, FitAI and similar) run long questionnaires (BMI, calories, goals).
  That is the friction the spec rules out.

## Decision

Five short steps, every one skippable by tapping Next with the default:

1. **Mode**: athlete mode (decides which stats lead).
2. **Experience**: only shapes which starter splits are suggested first.
3. **Training days**: weekday chips. They feed the daily quest (training day or rest day) and the reminder.
4. **Units**: kg or lb.
5. **Start**: the top suggested split as the main choice, two alternatives, "Import my history from Strong or Hevy"
   (opens the import screen straight away), or "Skip, I'll start with an empty workout".

When the chosen split has as many days as the weekdays picked, its days are pinned to those weekdays in order.
Otherwise it runs as a rotation, so nothing breaks when the counts differ.

Onboarding shows only on a real fresh install: not onboarded, no routines and no history. Someone restoring a backup
or upgrading never sees it. The notification permission (Android 13+) is asked once at the end, because the reminder
is the first thing that needs it.

The Awakening itself is the first Results screen (PR 17): "You have awakened" and the starting stats.

## Consequences

- No account, no goals questionnaire, no body data. Body metrics stay optional in the Hunter tab.
- Tests that start from an empty database must mark the user onboarded, or they land on onboarding.
