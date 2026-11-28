# 0005: Routines, splits and athlete modes

## Compared
- **openGym**: routines with weekday or rotation scheduling, supersets, drop sets, notes. Built-in starter plans (5×5, PPL, upper/lower, full body…).
- **Liftosaur** (astashov/liftosaur): programs as editable scripts (Liftoscript). Very powerful, but too much for Phase 1.
- **Flex** (brandonp2412/Flex): plans as a plain list of exercises per day, no set prescriptions.

## Picked
openGym's model, kept small:
- A routine is an ordered list of days. Each day can be pinned to weekdays, or left empty to mean "next in rotation".
  That gives any days, in any order.
- Each planned exercise holds its own list of sets (type, reps, weight, time, distance), rest time and notes.
  Supersets are a shared group number on neighbouring exercises.
- A day's exercises are stored as one JSON column. Routines are plans, not training facts, so they stay outside the event log.
- Starter templates are classic public-domain splits (full body, upper/lower, PPL, 5×5, a powerlifting base, runner + strength,
  mixed conditioning, hybrid). **Athlete modes only reorder the suggestions and change default rest times.** Every template and
  every exercise stays open to every mode.
