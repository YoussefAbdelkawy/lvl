package lvl.game

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract

/** What the app hands the game: the hunter's stats and a seed (the seed picks the gate layout). Grows in Phase 2 (gear, gate rank). */
data class RunConfig(
    val seed: Long,
    val str: Int,
    val vit: Int,
    val agi: Int,
    val sta: Int,
    val sense: Int,
) {
    fun toIntent(context: Context) = Intent(context, GameActivity::class.java)
        .putExtra(SEED, seed)
        .putExtra(STATS, intArrayOf(str, vit, agi, sta, sense))

    companion object {
        private const val SEED = "lvl.game.seed"
        private const val STATS = "lvl.game.stats"

        fun from(intent: Intent): RunConfig {
            val s = intent.getIntArrayExtra(STATS) ?: IntArray(5)
            return RunConfig(intent.getLongExtra(SEED, 0L), s[0], s[1], s[2], s[3], s[4])
        }
    }
}

/** What the game hands back. `cleared = false` covers death and quitting with back. */
data class RunResult(val cleared: Boolean, val durationMillis: Long, val seed: Long) {
    fun toIntent() = Intent().putExtra(CLEARED, cleared).putExtra(DURATION, durationMillis).putExtra(SEED, seed)

    companion object {
        private const val CLEARED = "lvl.game.cleared"
        private const val DURATION = "lvl.game.duration"
        private const val SEED = "lvl.game.result.seed"

        fun from(intent: Intent) = RunResult(
            intent.getBooleanExtra(CLEARED, false),
            intent.getLongExtra(DURATION, 0L),
            intent.getLongExtra(SEED, 0L),
        )
    }
}

/** The only door between the app and the game. */
class RunContract : ActivityResultContract<RunConfig, RunResult>() {
    override fun createIntent(context: Context, input: RunConfig) = input.toIntent(context)

    override fun parseResult(resultCode: Int, intent: Intent?): RunResult =
        if (resultCode == Activity.RESULT_OK && intent != null) RunResult.from(intent)
        else RunResult(cleared = false, durationMillis = 0L, seed = 0L)
}
