# 0022: Describe a workout, get cards

Status: accepted, 2026-12-24.

## Context

Searching for every exercise one by one makes building a plan boring. Master wants to say or type "bench press 4 sets
of 8, then squats and leg press 3 sets each", see the result as cards from an opened pack, and fix any wrong card with a
round pencil button. lvl is offline-first, has no server, and promises that it has no internet permission.

## Decision

**Understanding the text: rules on the phone** (`WorkoutText`, `ExerciseLexicon` in `core:stats`).
- Exercise names come from the catalogue, the user's own exercises, and a nickname list ("RDLs", "pec deck").
- A run of words is split into the fewest exercises that explain the most words, so dictated text needs no commas.
- Typos of one or two letters are corrected.
- Sets said once for a list count for the whole list. Weights are never shared.
- Nothing disappears silently. A near match is marked as a guess, an unknown exercise stays as a card that keeps its
  sets, and other words are listed as left out.

A cloud language model would read odd phrasing better, but needs a server, a key, money and a connection.

**Hearing: Moonshine Voice, Tiny streaming English** (MIT, `ai.moonshine:moonshine-voice`), in `core:speech`.

| Option | Download | Word error rate | Notes |
|---|---|---|---|
| Moonshine Tiny streaming | 45 MB | 12.0% | Picked |
| Moonshine Small streaming | 142 MB | 7.8% | One line and one file list to switch |
| Android's own recognizer | 0 | not published | Differs per phone, often sends audio to Google |

Error rates are Moonshine's published averages on general English, not gym talk. We hand the model a list of gym words
to expect, and the text step corrects small slips. It hasn't been measured on real gym speech yet.

**The model ships inside the APK.** Gradle downloads it at build time and checks each file's size and checksum.
Downloading it in the app would mean asking for the internet permission. The library's own request for that permission is
removed in the manifest, and a test guards it.

## Left for later

- Languages other than English.
- One description for several days. Everything goes into one day for now.
- Supersets and warm-up sets: said words are ignored, both can be set in the routine editor.
