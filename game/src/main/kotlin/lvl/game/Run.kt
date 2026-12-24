package lvl.game

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract
import lvl.core.stats.Skill

/** What the app hands the game: the hunter's stats, the two skills from their gear, and a seed (the seed picks the gate layout). */
data class RunConfig(
    val seed: Long,
    val str: Int,
    val vit: Int,
    val agi: Int,
    val sta: Int,
    val sense: Int,
    val skill1: Skill = Skill.SHIELD_BASH,
    val skill2: Skill = Skill.GROUND_SLAM,
) {
    fun toIntent(context: Context) = Intent(context, GameActivity::class.java)
        .putExtra(SEED, seed)
        .putExtra(STATS, intArrayOf(str, vit, agi, sta, sense))
        .putExtra(SKILLS, arrayOf(skill1.name, skill2.name))

    companion object {
        private const val SEED = "lvl.game.seed"
        private const val STATS = "lvl.game.stats"
        private const val SKILLS = "lvl.game.skills"

        fun from(intent: Intent): RunConfig {
            val s = intent.getIntArrayExtra(STATS) ?: IntArray(5)
            val k = intent.getStringArrayExtra(SKILLS).orEmpty()
            fun skill(i: Int, fallback: Skill) = Skill.entries.firstOrNull { it.name == k.getOrNull(i) } ?: fallback
            return RunConfig(intent.getLongExtra(SEED, 0L), s[0], s[1], s[2], s[3], s[4], skill(0, Skill.SHIELD_BASH), skill(1, Skill.GROUND_SLAM))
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
