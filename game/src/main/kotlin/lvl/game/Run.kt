package lvl.game

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract
import lvl.core.stats.GateFormat
import lvl.core.stats.Skill
import lvl.core.stats.Threat

/**
 * What the app hands the game: the hunter's stats, the two skills from their gear, and the board gate (seed for
 * the layout, rank, enemy families and the hidden adaptive difficulty).
 */
data class RunConfig(
    val seed: Long,
    val str: Int,
    val vit: Int,
    val agi: Int,
    val sta: Int,
    val sense: Int,
    val skill1: Skill = Skill.SHIELD_BASH,
    val skill2: Skill = Skill.GROUND_SLAM,
    val rank: Char = 'E',
    val threats: List<Threat> = DEFAULT_THREATS,
    val difficulty: Float = 1f,
    val format: GateFormat = GateFormat.GATE,
    val sound: Boolean = true,
    val music: Boolean = true,
) {
    fun toIntent(context: Context) = Intent(context, GameActivity::class.java)
        .putExtra(SEED, seed)
        .putExtra(STATS, intArrayOf(str, vit, agi, sta, sense))
        .putExtra(SKILLS, arrayOf(skill1.name, skill2.name))
        .putExtra(RANK, rank.toString())
        .putExtra(THREATS, threats.map { it.name }.toTypedArray())
        .putExtra(DIFFICULTY, difficulty)
        .putExtra(FORMAT, format.name)
        .putExtra(SOUND, sound)
        .putExtra(MUSIC, music)

    companion object {
        private const val SEED = "lvl.game.seed"
        private const val STATS = "lvl.game.stats"
        private const val SKILLS = "lvl.game.skills"
        private const val RANK = "lvl.game.rank"
        private const val THREATS = "lvl.game.threats"
        private const val DIFFICULTY = "lvl.game.difficulty"
        private const val FORMAT = "lvl.game.format"
        private const val SOUND = "lvl.game.sound"
        private const val MUSIC = "lvl.game.music"

        /** The M2 gate: Skirmishers and Brutes. */
        val DEFAULT_THREATS = listOf(Threat.SKIRMISHER, Threat.BRUTE)

        fun from(intent: Intent): RunConfig {
            val s = intent.getIntArrayExtra(STATS) ?: IntArray(5)
            val k = intent.getStringArrayExtra(SKILLS).orEmpty()
            fun skill(i: Int, fallback: Skill) = Skill.entries.firstOrNull { it.name == k.getOrNull(i) } ?: fallback
            val rank = intent.getStringExtra(RANK)?.firstOrNull()?.takeIf { it in "EDCBAS" } ?: 'E'
            val threats = intent.getStringArrayExtra(THREATS).orEmpty()
                .mapNotNull { name -> Threat.entries.firstOrNull { it.name == name } }
                .ifEmpty { DEFAULT_THREATS }
            return RunConfig(
                intent.getLongExtra(SEED, 0L), s[0], s[1], s[2], s[3], s[4],
                skill(0, Skill.SHIELD_BASH), skill(1, Skill.GROUND_SLAM),
                rank, threats, intent.getFloatExtra(DIFFICULTY, 1f).coerceIn(0.85f, 1.15f),
                GateFormat.entries.firstOrNull { it.name == intent.getStringExtra(FORMAT) } ?: GateFormat.GATE,
                intent.getBooleanExtra(SOUND, true),
                intent.getBooleanExtra(MUSIC, true),
            )
        }
    }
}

/** What the game hands back. `cleared = false` covers death and quitting with back. */
data class RunResult(val cleared: Boolean, val durationMillis: Long, val seed: Long, val rank: Char = 'E') {
    fun toIntent() = Intent().putExtra(CLEARED, cleared).putExtra(DURATION, durationMillis).putExtra(SEED, seed)
        .putExtra(RANK, rank.toString())

    companion object {
        private const val CLEARED = "lvl.game.cleared"
        private const val DURATION = "lvl.game.duration"
        private const val SEED = "lvl.game.result.seed"
        private const val RANK = "lvl.game.result.rank"

        fun from(intent: Intent) = RunResult(
            intent.getBooleanExtra(CLEARED, false),
            intent.getLongExtra(DURATION, 0L),
            intent.getLongExtra(SEED, 0L),
            intent.getStringExtra(RANK)?.firstOrNull() ?: 'E',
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
