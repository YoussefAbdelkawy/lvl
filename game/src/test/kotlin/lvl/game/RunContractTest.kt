package lvl.game

import android.app.Activity
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import lvl.core.stats.GateFormat
import lvl.core.stats.Skill
import lvl.core.stats.Threat
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RunContractTest {
    private val contract = RunContract()

    @Test
    fun configSurvivesTheIntent() {
        val config = RunConfig(
            seed = 42, str = 1, vit = 2, agi = 3, sta = 4, sense = 5, skill1 = Skill.PIERCING_LUNGE, skill2 = Skill.STILLNESS,
            rank = 'C', threats = listOf(Threat.SWARM, Threat.CASTER), difficulty = 0.91f, format = GateFormat.HUNT, sound = false, music = false,
        )
        val intent = contract.createIntent(ApplicationProvider.getApplicationContext(), config)
        assertThat(intent.component?.className).isEqualTo(GameActivity::class.java.name)
        assertThat(RunConfig.from(intent)).isEqualTo(config)
    }

    @Test
    fun missingSkillsFallBackToTheDefaults() {
        val intent = contract.createIntent(ApplicationProvider.getApplicationContext(), RunConfig(1, 0, 0, 0, 0, 0))
        intent.removeExtra("lvl.game.skills")
        assertThat(RunConfig.from(intent).skill1).isEqualTo(Skill.SHIELD_BASH)
        assertThat(RunConfig.from(intent).skill2).isEqualTo(Skill.GROUND_SLAM)
    }

    @Test
    fun missingBoardDetailsGiveTheOriginalEGate() {
        val intent = contract.createIntent(ApplicationProvider.getApplicationContext(), RunConfig(1, 0, 0, 0, 0, 0, rank = 'D', difficulty = 1.1f))
        intent.removeExtra("lvl.game.rank")
        intent.removeExtra("lvl.game.threats")
        intent.removeExtra("lvl.game.difficulty")
        intent.removeExtra("lvl.game.format")
        val config = RunConfig.from(intent)
        assertThat(config.rank).isEqualTo('E')
        assertThat(config.threats).isEqualTo(RunConfig.DEFAULT_THREATS)
        assertThat(config.difficulty).isEqualTo(1f)
        assertThat(config.format).isEqualTo(GateFormat.GATE)
    }

    @Test
    fun resultSurvivesTheIntent() {
        val result = RunResult(cleared = true, durationMillis = 1234, seed = 42, rank = 'D')
        assertThat(contract.parseResult(Activity.RESULT_OK, result.toIntent())).isEqualTo(result)
    }

    @Test
    fun backPressCountsAsNotCleared() {
        assertThat(contract.parseResult(Activity.RESULT_CANCELED, null).cleared).isFalse()
    }
}
