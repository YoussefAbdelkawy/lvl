package lvl.app

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import lvl.core.designsystem.ExerciseMedia
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ExerciseMediaTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clips = ExerciseMedia.all(context)

    @Test
    fun everyClipBelongsToAnExerciseInTheCatalogue() {
        val catalogue = context.assets.open("exercises.json").bufferedReader().readText()
        val ids = Regex("\"id\": \"([^\"]+)\"").findAll(catalogue).map { it.groupValues[1] }.toSet()
        assertThat(ids).containsAtLeastElementsIn(clips.keys)
        assertThat(clips.size).isAtLeast(148)
    }

    @Test
    fun everyClipHasAPictureAndAVideo() {
        clips.values.toSet().forEach { clip ->
            listOf(clip.picture, clip.video).forEach { path ->
                assertThat(context.assets.open(path).use { it.read() }).isNotEqualTo(-1)
            }
        }
    }

    @Test
    fun standInsSayWhatTheyShow() {
        assertThat(ExerciseMedia.clip(context, "og:0025")!!.standIn).isNull()
        assertThat(ExerciseMedia.clip(context, "og:0841")!!.standIn).isEqualTo("Pull-up")
        assertThat(ExerciseMedia.clip(context, "custom:mine")).isNull()
    }
}
