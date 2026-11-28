# 0004: Exercise library

## Compared
- **openGym catalogue** (DuarteSantos8/openGym `catalogue/exercises/*.json`): 6,554 entries, one JSON file each, with target and secondary muscles, equipment, category, hold/distance flags, description and steps. AGPL text; the older ExerciseDB-derived entries are MIT.
- **free-exercise-db** (yuhonas/free-exercise-db, Unlicense): ~870 exercises with images. Flatter muscle names, no hold/distance flags.
- **wger** (wger-project/wger): a server-side exercise wiki with a REST API. Needs a network, which goes against offline-first.

## Picked
openGym's catalogue, as decided, trimmed to a hand-picked list of **234** everyday exercises (`scripts/exercise-picks.txt`) plus
10 cardio entries of lvl's own (running, cycling, rowing…) that Health Connect can also feed.

- `scripts/gen_exercises.py` builds `core/data/src/main/assets/exercises.json` from an openGym checkout. It copies text only, never media.
- Muscle names collapse onto the 18 parts MuscleMap can draw, with openGym's own alias table (`frontend/src/lib/muscles.js`) ported.
  The three delt heads merge into one "Shoulders", and lats merge into upper back, because the body map draws one shape for each.
- Each exercise gets the stat family it feeds (spec section 7): olympic, plyometric, sprint and sled work → AGI; cardio → STA;
  stretching, mobility and core-only work → SENSE; everything else → STR/VIT, split later by the reps of each set.
- Ids are `og:<openGym id>` or `lvl:<name>` and never change. Seeding is an upsert keyed on id, so a catalogue update keeps history
  and routines intact. Custom exercises get `custom:<uuid>`.
