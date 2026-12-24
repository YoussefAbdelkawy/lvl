# lvl privacy policy

_Draft for review. Effective date: set on first release._

lvl is an offline gym tracker. It has no account, no server and no analytics. This policy says what the app touches
on your phone and what it does with it.

## The short version

- Everything you log stays on your phone. lvl has no internet permission, so it can't send anything anywhere.
- No ads, no trackers, no third-party SDKs that collect data.
- You can export or delete everything at any time from Settings.

## What lvl stores, on your phone only

- **Workouts:** exercises, sets, reps, weights, times, distances, notes and the date of each session.
- **Routines and custom exercises** you create.
- **Body measurements** you choose to enter (for example bodyweight or waist).
- **Quest and reward history** (which quests you picked and claimed).
- **Settings:** units, rest timer, training days, reminder time, Focus mode.

This lives in the app's private storage. Android's own device backup may include it if you have that turned on; that
is between you and your backup provider (for example Google), not lvl.

## Health Connect

If you allow it, lvl reads these from Health Connect:

| Data | Why |
|---|---|
| Steps | Rest-day and weekly step quests, and the Stamina stat |
| Exercise sessions | Counting cardio minutes from your watch or other apps, for cardio quests and Stamina |
| Heart rate (during exercise sessions only) | Judging how hard a cardio session was, for the Stamina stat |
| Sleep sessions | How long you slept, for the Sense stat and the daily Well Rested or Fatigued effect |
| Heart rate variability (RMSSD) | Compared with your own 30-day normal, for the Sense stat and the daily Primed or Strained effect |
| Resting heart rate | Compared with your own normal, for the Stamina stat and the daily Strained effect |

lvl only reads. It never writes to Health Connect, and the data it reads is used only for the features above, on your
phone. It is not shared, sold, or used for advertising. Health Connect data is used in line with the
[Health Connect Permissions policy](https://support.google.com/googleplay/android-developer/answer/12991134),
including its Limited Use requirements. You can revoke access at any time in Health Connect.

## Notifications

lvl can show a training-day reminder (at most one a day) and a rest-timer notification during a workout. You can turn
the reminder off in Settings or block notifications in Android settings.

## Microphone

When you tap the microphone to describe a workout, lvl listens until you tap again, for three minutes at most. A
speech model inside the app turns the sound into text on your phone. The sound is never saved and never leaves the
phone. You can type instead and never give this permission.

## Files you import or export

Importing a Strong or Hevy export, exporting CSV, and backing up or restoring all use Android's file picker. lvl only
sees the file you pick, only when you pick it.

## Deleting your data

Settings → Your data → **Delete all data** removes every workout, routine, custom exercise, body measurement, quest
and setting. Uninstalling the app also removes everything. There is nothing to delete on our side because nothing is
ever sent to us.

## Children

lvl is not aimed at children under 13 and does not knowingly collect anything from them (it collects nothing from
anyone).

## Changes

If this policy changes, the new version will be in the app's source repository and the store listing, with a new
effective date.

## Contact

Open an issue at https://github.com/YoussefAbdelkawy/lvl/issues.
