package lvl.feature.hunter

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import lvl.core.designsystem.LvlColors
import lvl.core.model.BodyGroup
import lvl.core.model.Muscle

/** One view of the body: its viewBox and a path list per MuscleMap part. */
class BodyView(val x: Float, val y: Float, val w: Float, val h: Float, val parts: Map<String, List<Path>>)

@Serializable
private data class RawView(val viewBox: String, val parts: Map<String, List<String>>)

private var cache: Pair<BodyView, BodyView>? = null

/** The MuscleMap outlines (MIT, via openGym), parsed once per process. */
private suspend fun loadBody(context: Context): Pair<BodyView, BodyView> = cache ?: withContext(Dispatchers.Default) {
    val raw = context.assets.open("bodymap.json").bufferedReader().use { it.readText() }
    val views = Json.decodeFromString<Map<String, RawView>>(raw)
    fun view(r: RawView): BodyView {
        val (x, y, w, h) = r.viewBox.split(' ').map { it.toFloat() }
        return BodyView(x, y, w, h, r.parts.mapValues { (_, paths) -> paths.map { PathParser().parsePathString(it).toPath() } })
    }
    (view(views.getValue("front")) to view(views.getValue("back"))).also { cache = it }
}

private val muscleBySvg = Muscle.entries.associateBy { it.svgId }

/**
 * Front and back, each muscle tinted by its group's level relative to your strongest group.
 * What you skip stays dark: the map doubles as "what am I missing?".
 */
@Composable
fun BodyMap(levels: Map<BodyGroup, Int>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val body by produceState<Pair<BodyView, BodyView>?>(cache) { value = loadBody(context) }
    val max = levels.values.maxOrNull()?.takeIf { it > 0 } ?: 1
    val describe = "Body map. " + BodyGroup.entries.joinToString { "${it.label} level ${levels[it] ?: 0}" }
    Row(modifier.semantics { contentDescription = describe }) {
        val (front, back) = body ?: return@Row
        listOf(front, back).forEach { v ->
            Canvas(Modifier.weight(1f).aspectRatio(v.w / v.h)) {
                val scale = minOf(size.width / v.w, size.height / v.h)
                withTransform({ scale(scale, scale, pivot = androidx.compose.ui.geometry.Offset.Zero) }) {
                    translate(-v.x, -v.y) {
                        v.parts.forEach { (part, paths) ->
                            val muscle = muscleBySvg[part]
                            val color = if (muscle == null) LvlColors.Line.copy(alpha = 0.6f)
                            else LvlColors.Accent.copy(alpha = 0.12f + 0.88f * ((levels[muscle.group] ?: 0).toFloat() / max))
                            paths.forEach { p ->
                                drawPath(p, color)
                                drawPath(p, LvlColors.Background, style = Stroke(width = 1.5f / scale))
                            }
                        }
                    }
                }
            }
        }
    }
}

