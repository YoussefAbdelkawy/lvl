package lvl.core.designsystem

import java.util.Locale

/** 100 → "100", 102.5 → "102.5". Weights and other gym numbers never need more than one decimal. */
fun formatNumber(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else "%.1f".format(Locale.US, v)

/** 95 → "1:35". */
fun formatClock(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(Locale.US, s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(Locale.US, s / 60, s % 60)
}
