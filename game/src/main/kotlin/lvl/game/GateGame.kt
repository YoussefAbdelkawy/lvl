package lvl.game

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.utils.TimeUtils
import com.badlogic.gdx.utils.viewport.ExtendViewport
import lvl.game.core.Gate
import lvl.game.core.GateGenerator
import lvl.game.core.Movement
import lvl.game.core.Point
import lvl.game.core.RoomRole
import lvl.game.core.Tile
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min

/**
 * Phase 2, milestone 1: a walkable E-rank gate. Move with a floating thumb stick (left part of the screen) or
 * WASD, walk through the six rooms and step on the gold portal in the boss room to clear. Combat arrives in M2.
 */
class GateGame(
    private val config: RunConfig,
    private val onFinish: (RunResult) -> Unit,
) : ApplicationAdapter() {
    private lateinit var gate: Gate
    private lateinit var shapes: ShapeRenderer
    private lateinit var batch: SpriteBatch
    private lateinit var font: BitmapFont
    private val camera = OrthographicCamera()
    private val viewport = ExtendViewport(VIEW_TILES, VIEW_TILES, camera)
    private val hud = OrthographicCamera()

    private var px = 0f
    private var py = 0f
    private var speed = 0f
    private var startedAt = 0L
    private var finished = false
    private var time = 0f

    private val stick = Stick()

    override fun create() {
        gate = GateGenerator.generate(config.seed)
        shapes = ShapeRenderer()
        batch = SpriteBatch()
        font = BitmapFont().apply { data.setScale(maxOf(1f, Gdx.graphics.density * 1.1f)) }
        px = gate.start.x + 0.5f
        py = gate.start.y + 0.5f
        speed = Movement.speed(config.agi)
        camera.position.set(px, py, 0f)
        Gdx.input.inputProcessor = stick
        startedAt = TimeUtils.millis()
    }

    override fun resize(width: Int, height: Int) {
        viewport.update(width, height)
        hud.setToOrtho(false, width.toFloat(), height.toFloat())
    }

    override fun render() {
        val dt = min(Gdx.graphics.deltaTime, 1 / 30f)
        time += dt
        update(dt)

        Gdx.gl.glClearColor(BG.r, BG.g, BG.b, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)

        viewport.apply()
        shapes.projectionMatrix = camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        drawMap()
        drawPortal()
        drawHunter()
        shapes.end()

        shapes.projectionMatrix = hud.combined
        shapes.begin(ShapeRenderer.ShapeType.Line)
        stick.draw(shapes)
        shapes.end()

        batch.projectionMatrix = hud.combined
        batch.begin()
        val room = gate.roomAt(Point(floor(px).toInt(), floor(py).toInt()))
        val label = room?.let { "ROOM ${it.index + 1}/${gate.rooms.size}  ${it.role.name}" } ?: "CORRIDOR"
        font.color = MUTED
        font.draw(batch, "[ SYSTEM ]  ${gate.rank}-RANK GATE", PAD, hud.viewportHeight - PAD)
        font.color = CYAN
        font.draw(batch, label, PAD, hud.viewportHeight - PAD - font.lineHeight * 1.3f)
        batch.end()
    }

    private fun update(dt: Float) {
        val dir = stick.direction()
        if (dir.len2() > 0f) {
            val (nx, ny) = Movement.move(gate.map, px, py, dir.x * speed * dt, dir.y * speed * dt, RADIUS)
            px = nx
            py = ny
        }
        // Ease the camera after the hunter.
        camera.position.x += (px - camera.position.x) * min(1f, dt * 8f)
        camera.position.y += (py - camera.position.y) * min(1f, dt * 8f)
        camera.update()

        if (!finished && hypot(px - (gate.portal.x + 0.5f), py - (gate.portal.y + 0.5f)) < 0.8f) {
            finished = true
            onFinish(RunResult(cleared = true, durationMillis = TimeUtils.timeSinceMillis(startedAt), seed = config.seed))
        }
    }

    private fun drawMap() {
        val halfW = viewport.worldWidth / 2 + 1
        val halfH = viewport.worldHeight / 2 + 1
        val x0 = maxOf(0, (camera.position.x - halfW).toInt())
        val x1 = min(gate.map.width - 1, (camera.position.x + halfW).toInt())
        val y0 = maxOf(0, (camera.position.y - halfH).toInt())
        val y1 = min(gate.map.height - 1, (camera.position.y + halfH).toInt())
        for (y in y0..y1) for (x in x0..x1) {
            when (gate.map[x, y]) {
                Tile.VOID -> Unit
                Tile.WALL -> {
                    shapes.color = WALL
                    shapes.rect(x.toFloat(), y.toFloat(), 1f, 1f)
                    // A thin cyan rim where a wall faces floor reads as the System's hologram edge.
                    if (gate.map.isWalkable(x, y - 1)) {
                        shapes.color = RIM
                        shapes.rect(x.toFloat(), y.toFloat(), 1f, 0.08f)
                    }
                }
                Tile.FLOOR, Tile.DOOR -> {
                    val role = gate.roomAt(Point(x, y))?.role
                    shapes.color = when {
                        gate.map[x, y] == Tile.DOOR -> DOOR
                        role == RoomRole.ELITE -> FLOOR_ELITE
                        role == RoomRole.BOSS -> FLOOR_BOSS
                        else -> FLOOR
                    }
                    shapes.rect(x + 0.03f, y + 0.03f, 0.94f, 0.94f)
                }
            }
        }
        // Where enemies will rise in M2: faint rift marks.
        shapes.color = RIFT
        gate.rooms.forEach { room -> room.spawns.forEach { shapes.circle(it.x + 0.5f, it.y + 0.5f, 0.3f, 16) } }
    }

    private fun drawPortal() {
        val cx = gate.portal.x + 0.5f
        val cy = gate.portal.y + 0.5f
        val pulse = 0.85f + 0.15f * MathUtils.sin(time * 3f)
        shapes.setColor(GOLD.r, GOLD.g, GOLD.b, 0.18f)
        shapes.circle(cx, cy, 1.3f * pulse, 32)
        shapes.color = GOLD
        shapes.circle(cx, cy, 0.55f * pulse, 32)
    }

    private fun drawHunter() {
        shapes.setColor(CYAN.r, CYAN.g, CYAN.b, 0.2f)
        shapes.circle(px, py, RADIUS * 2.2f, 24)
        shapes.color = CYAN
        shapes.circle(px, py, RADIUS, 24)
    }

    override fun dispose() {
        shapes.dispose()
        batch.dispose()
        font.dispose()
    }

    /** Floating thumb stick: touch anywhere on the left 60% of the screen, drag to move. WASD/arrows too. */
    private inner class Stick : InputAdapter() {
        private var pointer = -1
        private val origin = Vector2()
        private val current = Vector2()
        private val out = Vector2()
        private val maxPx get() = 50f * maxOf(1f, Gdx.graphics.density)

        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (this.pointer != -1 || screenX > Gdx.graphics.width * 0.6f) return false
            this.pointer = pointer
            origin.set(screenX.toFloat(), Gdx.graphics.height - screenY.toFloat())
            current.set(origin)
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != this.pointer) return false
            current.set(screenX.toFloat(), Gdx.graphics.height - screenY.toFloat())
            return true
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != this.pointer) return false
            this.pointer = -1
            return true
        }

        override fun touchCancelled(screenX: Int, screenY: Int, pointer: Int, button: Int) =
            touchUp(screenX, screenY, pointer, button)

        fun direction(): Vector2 {
            out.setZero()
            if (pointer != -1) {
                out.set(current).sub(origin)
                val len = out.len()
                // Small dead zone, then full speed at maxPx.
                if (len < maxPx * 0.15f) out.setZero() else out.scl(min(1f, len / maxPx) / len)
            }
            val k = Gdx.input
            if (k.isKeyPressed(Input.Keys.A) || k.isKeyPressed(Input.Keys.LEFT)) out.x -= 1f
            if (k.isKeyPressed(Input.Keys.D) || k.isKeyPressed(Input.Keys.RIGHT)) out.x += 1f
            if (k.isKeyPressed(Input.Keys.W) || k.isKeyPressed(Input.Keys.UP)) out.y += 1f
            if (k.isKeyPressed(Input.Keys.S) || k.isKeyPressed(Input.Keys.DOWN)) out.y -= 1f
            return out.limit(1f)
        }

        fun draw(shapes: ShapeRenderer) {
            if (pointer == -1) return
            shapes.setColor(CYAN.r, CYAN.g, CYAN.b, 0.35f)
            shapes.circle(origin.x, origin.y, maxPx, 40)
            val knob = Vector2(current).sub(origin).limit(maxPx).add(origin)
            shapes.setColor(CYAN.r, CYAN.g, CYAN.b, 0.8f)
            shapes.circle(knob.x, knob.y, maxPx * 0.35f, 24)
        }
    }

    private companion object {
        const val VIEW_TILES = 14f
        const val RADIUS = 0.4f
        const val PAD = 24f

        // System palette, from the chosen demo.
        val BG: Color = Color.valueOf("0A0F18")
        val FLOOR: Color = Color.valueOf("0D1626")
        val FLOOR_ELITE: Color = Color.valueOf("1A1420")
        val FLOOR_BOSS: Color = Color.valueOf("16122A")
        val DOOR: Color = Color.valueOf("12304A")
        val WALL: Color = Color.valueOf("1B2A40")
        val RIM: Color = Color.valueOf("4FC3F7").apply { a = 0.45f }
        val RIFT: Color = Color.valueOf("FF6B6B").apply { a = 0.22f }
        val CYAN: Color = Color.valueOf("4FC3F7")
        val GOLD: Color = Color.valueOf("FFC857")
        val MUTED: Color = Color.valueOf("8BA3C0")
    }
}
