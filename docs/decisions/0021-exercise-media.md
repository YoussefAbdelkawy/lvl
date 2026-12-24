# 0021: Exercise pictures and videos

Status: accepted, 2026-12-24.

## Context

Master wants a picture and a video for every exercise, visible while picking exercises and building a plan. The app is
offline-first and AGPL-3.0, so the media must be bundled and free to redistribute.

## Compared

| Source | Media | Licence | Verdict |
|---|---|---|---|
| [free-exercise-3d](https://github.com/webmatehq/free-exercise-3d) | 139 looping videos and stills, worked muscles in red | CC0 | **Main source** |
| [Zfour Motion](https://github.com/pedrohrod/zfour-motion) | 105 looping videos and stills | MIT | **Fills gaps** (20 exercises) |
| [Everkinetic](https://github.com/everkinetic/data) | two-pose drawings, no video | CC BY-SA 4.0 | Not used: pictures only |
| [free-exercise-db](https://github.com/yuhonas/free-exercise-db) | two photos each | Unlicense, but other projects report the photos were scraped | Rejected |
| wger | few videos, mixed licences per file | CC BY-SA | Rejected: needs a network, patchy |
| openGym / Gym visual, RepDB, MoveKit | full sets | commercial or no redistribution | Rejected |

## Decision

- 148 of the 234 catalogue exercises have a clip: 133 pairs of files, 7.9 MB in the APK. `tools/exercise-media/clips.txt` is
  the mapping and `build.py` copies the files.
- Some exercises share the clip of a close variation, for example Weighted Pull-up shows Pull-up. These are marked `~` in
  `clips.txt`, and the app says "Closest match shown" under the video.
- Exercises without a clip, and custom ones, show a tile with their first letter. Master chose on Dec 24 to ship only
  ready-made clips rather than render the missing ones.
- `ExerciseThumb`, `ExerciseVideo` and `ExercisePreviewDialog` in `core:designsystem` take an exercise id, so any screen can use them.
  Playback is Android's own `MediaPlayer`; no new library.

Neither source has been reviewed by a trainer, and both say so.
