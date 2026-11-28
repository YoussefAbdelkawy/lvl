package lvl.game

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.utils.TimeUtils

/**
 * Wiring check only: drag the cyan square onto the gold one to "clear" the run.
 * Real combat replaces this in Phase 2.
 */
class SquareGame(
    private val config: RunConfig,
    private val onFinish: (RunResult) -> Unit,
) : ApplicationAdapter() {
    private lateinit var shapes: ShapeRenderer
    private val player = Rectangle()
    private val goal = Rectangle()
    private var startedAt = 0L
    private var finished = false

    override fun create() {
        shapes = ShapeRenderer()
        val size = Gdx.graphics.height / 8f
        MathUtils.random.setSeed(config.seed)
        player.set(size, size, size, size)
        goal.set(
            MathUtils.random(Gdx.graphics.width / 2f, Gdx.graphics.width - size * 2),
            MathUtils.random(size, Gdx.graphics.height - size * 2),
            size,
            size,
        )
        startedAt = TimeUtils.millis()
    }

    override fun render() {
        if (Gdx.input.isTouched) {
            player.setCenter(Gdx.input.x.toFloat(), (Gdx.graphics.height - Gdx.input.y).toFloat())
        }
        Gdx.gl.glClearColor(0.027f, 0.043f, 0.078f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GOLD
        shapes.rect(goal.x, goal.y, goal.width, goal.height)
        shapes.color = CYAN
        shapes.rect(player.x, player.y, player.width, player.height)
        shapes.end()

        if (!finished && player.overlaps(goal)) {
            finished = true
            onFinish(RunResult(cleared = true, durationMillis = TimeUtils.timeSinceMillis(startedAt), seed = config.seed))
        }
    }

    override fun dispose() = shapes.dispose()

    private companion object {
        val CYAN: Color = Color.valueOf("4FC3F7")
        val GOLD: Color = Color.valueOf("FFC857")
    }
}
