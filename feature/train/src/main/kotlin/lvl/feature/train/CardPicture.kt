package lvl.feature.train

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import lvl.core.designsystem.ExerciseMedia
import lvl.core.designsystem.ExerciseThumb
import lvl.core.designsystem.ExerciseVideo
import lvl.core.model.Exercise

/** The exercise's picture, as large as fits, or its video when [playing]. Draws [otherwise] for exercises without one. */
@Composable
internal fun CardPicture(exercise: Exercise, playing: Boolean, modifier: Modifier = Modifier, otherwise: @Composable () -> Unit) {
    val context = LocalContext.current
    val clip = remember(exercise.id) { ExerciseMedia.clip(context, exercise.id) }
    if (clip == null) {
        Box(modifier, contentAlignment = Alignment.Center) { otherwise() }
        return
    }
    BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        // The video writes a line under itself when it shows a close match instead of the exact exercise.
        val side = minOf(maxWidth, maxHeight - if (clip.standIn == null) 0.dp else 28.dp).coerceAtLeast(48.dp)
        if (playing) ExerciseVideo(exercise.id, exercise.name, Modifier.width(side))
        else ExerciseThumb(exercise.id, exercise.name, size = side)
    }
}
