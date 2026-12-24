package lvl.core.designsystem

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.provider.Settings
import android.util.LruCache
import android.view.Surface
import android.view.TextureView
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A bundled picture and looping video. [standIn] names the movement shown when it's a close match, not the exact exercise. */
data class ExerciseClip(val name: String, val standIn: String?) {
    val picture get() = "$MEDIA_DIR/$name.webp"
    val video get() = "$MEDIA_DIR/$name.mp4"
}

/** Which clip belongs to which exercise. Built by tools/exercise-media/build.py; custom exercises have none. */
object ExerciseMedia {
    @Volatile private var clips: Map<String, ExerciseClip>? = null

    fun clip(context: Context, exerciseId: String): ExerciseClip? = all(context)[exerciseId]

    fun all(context: Context): Map<String, ExerciseClip> = clips ?: context.assets.open("$MEDIA_DIR/index.txt")
        .bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() }.associate { line ->
                val (id, clip, standIn) = line.split('|')
                id to ExerciseClip(clip, standIn.ifBlank { null })
            }
        }.also { clips = it }
}

/** Small square picture of an exercise, or its first letter when there's no picture. Tapping it, if set, should show the video. */
@Composable
fun ExerciseThumb(exerciseId: String, name: String, modifier: Modifier = Modifier, size: Dp = 64.dp, onClick: (() -> Unit)? = null) {
    val context = LocalContext.current
    val clip = remember(exerciseId) { ExerciseMedia.clip(context, exerciseId) }
    val base = modifier.size(size).clip(ThumbShape)
    if (clip == null) {
        LetterTile(name, base)
        return
    }
    Box(
        if (onClick == null) base
        else base.clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Show how to do $name" },
    ) { ClipPicture(clip, small = true) }
}

/** The exercise's video, looping without sound. Tap to pause. Draws nothing when the exercise has no clip. */
@Composable
fun ExerciseVideo(exerciseId: String, name: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val clip = remember(exerciseId) { ExerciseMedia.clip(context, exerciseId) } ?: return
    // People who turned animations off in Android start on the still picture.
    var playing by remember(clip) {
        mutableStateOf(Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f)
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(PanelShape)
                .clickable(role = Role.Button, onClickLabel = if (playing) "Pause" else "Play") { playing = !playing }
                .semantics { contentDescription = "Video of $name" },
            contentAlignment = Alignment.Center,
        ) {
            ClipPicture(clip, small = false)
            AndroidView(
                factory = { LoopingVideoView(it) },
                update = { it.show(clip.video); it.playing = playing },
                onRelease = { it.release() },
                modifier = Modifier.fillMaxSize(),
            )
            if (!playing) Icon(
                Icons.Filled.PlayArrow, contentDescription = null, tint = LvlColors.Text,
                modifier = Modifier.size(64.dp).background(LvlColors.Background.copy(alpha = 0.7f), CircleShape),
            )
        }
        clip.standIn?.let {
            Text("Closest match shown: $it", style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted)
        }
    }
}

/** Video and muscles of one exercise on top of the current screen. [confirm] is an optional main action, such as adding it. */
@Composable
fun ExercisePreviewDialog(
    exerciseId: String,
    name: String,
    details: String,
    onDismiss: () -> Unit,
    confirm: String? = null,
    onConfirm: () -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExerciseVideo(exerciseId, name)
                Text(details, color = LvlColors.Muted)
            }
        },
        confirmButton = { if (confirm != null) TextButton(onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onDismiss) { Text("Close") } },
    )
}

@Composable
private fun LetterTile(name: String, modifier: Modifier) {
    Box(
        modifier.background(LvlColors.Background).border(1.dp, LvlColors.Line, ThumbShape).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(name.take(1).uppercase(), style = MaterialTheme.typography.headlineSmall, color = LvlColors.Muted)
    }
}

@Composable
private fun ClipPicture(clip: ExerciseClip, small: Boolean) {
    val assets = LocalContext.current.assets
    val key = if (small) clip.picture else clip.picture + "#large"
    // Keyed on the picture, so a row that is reused for another exercise never keeps the old one.
    var picture by remember(key) { mutableStateOf<ImageBitmap?>(pictures[key]) }
    LaunchedEffect(key) {
        if (picture == null) picture = withContext(Dispatchers.IO) {
            val options = BitmapFactory.Options().apply {
                inSampleSize = if (small) 2 else 1
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            assets.open(clip.picture).use { BitmapFactory.decodeStream(it, null, options) }?.asImageBitmap()
        }?.also { pictures.put(key, it) }
    }
    val image = picture
    if (image == null) Box(Modifier.fillMaxSize().background(ClipBackground))
    else Image(image, contentDescription = null, modifier = Modifier.fillMaxSize())
}

/** Plays one bundled video in a loop while it's on screen. Stays see-through until the first frame, so the picture shows under it. */
private class LoopingVideoView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    private var path: String? = null
    private var player: MediaPlayer? = null
    private var prepared = false
    private var visible = true

    var playing = true
        set(value) { field = value; sync() }

    init {
        alpha = 0f
        isOpaque = false
        surfaceTextureListener = this
    }

    fun show(video: String) {
        if (video == path) return
        path = video
        surfaceTexture?.takeIf { isAvailable }?.let(::open)
    }

    fun release() {
        player?.release()
        player = null
        prepared = false
        alpha = 0f
    }

    private fun open(texture: SurfaceTexture) {
        release()
        val video = path ?: return
        val next = MediaPlayer()
        player = next
        try {
            context.assets.openFd(video).use { next.setDataSource(it) }
            val surface = Surface(texture)
            next.setSurface(surface)
            surface.release()
            next.isLooping = true
            next.setVolume(0f, 0f)
            next.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) alpha = 1f
                false
            }
            next.setOnErrorListener { _, _, _ -> release(); true }
            next.setOnPreparedListener { prepared = true; sync() }
            next.prepareAsync()
        } catch (_: IOException) {
            release() // the still picture stays
        }
    }

    private fun sync() {
        val p = player?.takeIf { prepared } ?: return
        if (playing && visible) p.start() else if (p.isPlaying) p.pause()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        visible = visibility == View.VISIBLE
        sync()
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) = open(surface)
    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit
    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        release()
        return true
    }
}

private const val MEDIA_DIR = "exercise_media"
private val ThumbShape = RoundedCornerShape(8.dp)
private val ClipBackground = Color(0xFFECECEA)
private val pictures = LruCache<String, ImageBitmap>(80)
