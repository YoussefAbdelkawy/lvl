# 0006: Event log and derived tables

## Compared
- **LiftLog** (LiftLog/LiftLog): local-first. Sessions are stored as whole protobuf blobs and rewritten on every change. Simple, but there's no history of changes and nothing to replay.
- **openGym**: one JSON document per workout, with sync by timestamps per field. Good for sync, but there's no single list of facts.
- **Event sourcing with projections** (the classic CQRS shape, e.g. Axon or EventStoreDB samples): facts are appended, and read tables are rebuilt from them.

## Picked
A small event-sourcing setup inside Room:
- `event` is append-only: `workout_started`, `set_logged`, `set_unlogged`, `workout_finished`, `workout_discarded`
  (more come with quests, bodyweight and imports). Each row holds a JSON payload with everything needed to replay it.
- `workout` and `workout_set` are **derived**. Live code and `rebuild()` go through the same `project(event)`
  function, so they can't drift apart. A test logs a session, rebuilds from the log, and checks the history is identical.
- The values of sets that aren't done yet are drafts, not facts. They go straight into `workout_set`, so the
  steppers don't spam the log. Editing a set that is done appends a new `set_logged` (last write wins on replay).
- Stats are computed from the derived sets by pure functions in `core:stats`, so fixing a formula means recomputing, not migrating data.
