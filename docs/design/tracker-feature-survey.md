# Open-source tracker survey and athlete customization (2026-11-27)

## openGym, the base (read from its repo)
openGym is licensed AGPL-3.0 (~24k stars). It's a JavaScript web app wrapped with Capacitor for Android and iOS, and it can be self-hosted.

It already has:
- **Exercises and programs:** 5,600+ exercises with animations and a body-map browser, starter plans, weekday or rotation scheduling, supersets, drop sets, rest-pause, timed sets, cardio by time and speed, planned deloads, custom exercises with your own media.
- **Workout logging:** guided sessions with prefill, rest timer, live PRs, optional RIR/RPE, plate math per gym (each gym with its own plates and machine stacks), per-side reps, a backup-exercise swap when a machine is taken.
- **Progression:** rules (linear, GreyskullLP, double and triple progression), stall → deload, e1RM curves, structural balance ratios, an activity heatmap, a 3-mode muscle map (volume, recovering, untrained).
- **Body and data:** bodyweight goals, progress photos, editing workouts after the fact, import from FitNotes, Strong and Hevy, JSON/CSV export, plan sharing and PDF, 26 languages, Health Connect both ways, gym-arrival reminder, Apple Watch, widgets.
- **Modules and extras:** modules you can switch off, an AI coach, an MCP server, webhooks.
- **On its roadmap:** circuits/AMRAP/EMOM/Tabata/run-walk player, Strava, WebDAV backup, RPE auto-regulation, skins, friends on the same server, Wear OS, Google Play.

**What this means for us:** openGym's tracker is already excellent, so our tracker should match it rather than try to beat it. Its code is AGPL, which means:
- We can reuse its code only if our app is also open source under AGPL.
- Otherwise we use it as a feature reference only.

## Other repos checked (stars → useful ideas openGym doesn't have)
| Repo | What's worth taking |
|---|---|
| astashov/liftosaur (788, PWA) | **Programmable progression** ("Liftoscript"): every program is editable logic. Built-in 5/3/1, GZCLP, Starting Strength. A playground to test a program before using it. Shareable program links. Bodyweight correlated with lift graphs. |
| gymcoach-app/gymcoach (202) | **Programs "as written"** (5/3/1, GZCLP, nSuns). **Cardio from watch files** (FIT, TCX, GPX) with no cloud account. A coach that explains *why*. |
| LiamMorrow/LiftLog (615, React Native) | **End-to-end encrypted friend feeds**: social without exposing data. Local-first, no sign-up. |
| jovandeginste/workout-tracker (1.2k) | Running-focused: GPX/TCX/FIT upload, **route segments that auto-detect your attempts** (personal "Strava segments"), **equipment tracking** (e.g. shoe mileage), location heatmap. |
| OpenTracks (1.4k, Android) | GPS tracking with **voice announcements** (pace, distance), BLE heart-rate sensors, barometric altitude, auto-export. |
| OpenStrap/edge (975) | Using wearables without subscriptions: sleep, HR, recovery data. |
| kostecky/VBT-Barbell-Tracker (86) | **Camera bar-speed tracking** (velocity-based training) for real-time "stop the set" feedback. It's a proof of concept, so this is a far-future idea. |
| brandonp2412/Flex (461, Flutter, MIT) | Offline-first strength + cardio in one app, heavy customization. |
| wger (7.3k) | Exercise wiki, REST API, multi-user gym management. |
| Snouzy/workout-cool (8.7k) | Coaching platform with a large exercise DB. |
| brodeurlv/fastnfitness | Strength, cardio *and* isometric tracking, a built-in music player (skip). |

## Features to add on top of openGym's base
1. **Programmable progression:** program templates you can edit (Liftosaur-style). For non-coders it's a simple rule editor, with programs as written (5/3/1, GZCLP, nSuns, Sheiko-style blocks).
2. **Watch-file import** (FIT/TCX/GPX) besides Health Connect, so runners don't need Strava.
3. **Personal segments:** repeat routes detected automatically, with a PR per segment. This is great as "gate" content for runners.
4. **Equipment log:** shoe mileage, belt, sleeves, with a "retire your shoes at 600 km" hint.
5. **Encrypted friend feed** (LiftLog-style) for the party and guild features.
6. **Recovery inputs:** sleep, HRV and resting HR from Health Connect. Shown as a "readiness" gauge and fed into SENSE, never a penalty.
7. **Programs as shareable links:** fits the community split library.
8. *Far future:* camera bar-velocity tracking.

## Customization per athlete type
On first launch you pick a **training identity** (Lifter / Powerlifter / Runner / CrossFit / Hybrid). It sets up modules, the home screen, default programs and how stats are fed. It never locks anything, and you can mix or change it anytime.

### Powerlifters
- **Programs:** 5/3/1, nSuns, GZCLP, Sheiko-style and RTS/RPE blocks. Peaking and taper blocks, and %-of-1RM loading from a training max.
- **RPE/RIR autoregulation:** "top single @8, then back-offs at −10%" computed live. Estimated 1RM from RPE (RPE chart).
- **Meet mode:** plan your openers, 2nd and 3rd attempts; attempt selector; warm-up room timeline; IPF/USAPL weight-class tracker; Wilks/DOTS/GL points.
- **Competition-standard tags:** pause, depth, commands. The verified video link can be tagged "comp standard".
- **Lift-specific views:** sticking-point notes, variation tracking (e.g. tempo squat or spoto press feeding the main lift).
- **Game link:** a squat/bench/deadlift-total **Hunter Rank path** (already the default). Rank-Up Trials can line up with meet day ("Meet Gate").

### Runners
- GPS run tracking (or import from a watch, FIT/GPX, or Health Connect), voice pace announcements, interval workouts (e.g. 6×800 m @ 5K pace) with audio cues.
- **Training zones:** heart rate and pace zones from a test or race result. Weekly mileage with a 10% ramp warning. Long-run and tempo tags.
- **Race predictor** (Riegel/VDOT), race calendar, taper.
- **Personal segments and route PRs.** Shoe mileage.
- **Run plans:** couch-to-5K, 10K, half, marathon (editable).
- **Game link:**
  - Stats: STA (volume), AGI (speed work, intervals) and SENSE (consistency).
  - Rank: an **Endurance Hunter Rank path**: 5K time or VO₂max, age- and sex-graded.
  - Gates: segment PRs unlock "Pursuit" gates (chase-type bosses that favor AGI).

### CrossFitters
- **WOD logger:** For Time, AMRAP (rounds + reps), EMOM, Tabata, Chipper, Ladder. A full-screen timer with audio cues. RX/Scaled tags.
- **Benchmark library:** the classic named benchmark workouts plus your own, with PR history per benchmark. Use generic names in the app, or user-entered names, to avoid trademark issues.
- **Mixed-modal parsing:** one WOD credits each movement (e.g. thrusters → legs/shoulders, pull-ups → back) on the body map.
- **Skill tracking:** gymnastics progressions (kipping → butterfly pull-ups, first muscle-up, handstand walk distance).
- **Game link:**
  - Stats: WODs feed AGI and STA heavily, plus STR from barbell parts. That makes a "hybrid striker" build.
  - Rank: a **Calisthenics/Gymnastics rank path** (strict pull-ups, muscle-ups, HSPU).
  - Gates: benchmarks become "Trial Gates" you can re-attempt to beat your old score.

### Everyone (customization)
- **Home screen:** pick the modules shown on Today (cardio, body, game strip, readiness).
- **Units and loading:** mixed units per exercise (kg barbell, lb machines), micro-plates, custom bars.
- **Set types per exercise:** weight × reps, time, distance, rounds+reps, height/distance for jumps.
- **Themes:** System skins as cosmetics (fits the tip-jar idea).
- **Stat routing override:** advanced users can say "count this exercise as AGI".
