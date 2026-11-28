package lvl.core.stats

/** Estimated one-rep max (Epley, spec section 7): load × (1 + reps / 30). One rep is the load itself. */
fun e1rm(loadKg: Double, reps: Int): Double = when {
    reps <= 0 || loadKg <= 0.0 -> 0.0
    reps == 1 -> loadKg
    else -> loadKg * (1 + reps / 30.0)
}

/**
 * Whether a set beats the best earlier estimated 1RM. A first-ever set sets the baseline and is no PR:
 * otherwise every new exercise would flash gold.
 */
fun isPr(loadKg: Double, reps: Int, bestEarlierE1rm: Double?): Boolean =
    bestEarlierE1rm != null && bestEarlierE1rm > 0.0 && e1rm(loadKg, reps) > bestEarlierE1rm + 1e-9
