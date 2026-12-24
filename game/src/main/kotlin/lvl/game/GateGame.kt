package lvl.game

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.TimeUtils
import com.badlogic.gdx.utils.viewport.ExtendViewport
import lvl.game.core.CombatEvent
import lvl.game.core.Foe
import lvl.game.core.FoeAttack
import lvl.game.core.FoeKind
import lvl.game.core.FoeState
import lvl.core.stats.GateFormat
import lvl.game.core.GateGenerator
import lvl.game.core.GateRank
import lvl.game.core.GateRun
import lvl.game.core.Hunter
import lvl.game.core.HunterStats
import lvl.game.core.Moves
import lvl.game.core.Point
import lvl.game.core.RoomRole
import lvl.game.core.RunState
import lvl.game.core.Tile
import kotlin.math.max
import kotlin.math.min

/**
 * Phase 2: an E-rank gate with combat. Rules live in `:game:core` ([GateRun]); this class only reads input and
 * draws. Move with the floating stick on the left; the hunter attacks the nearest enemy by itself; Dodge and the two
 * skills (from the worn Weapon and Relic) are the buttons on the right (Space, J and K on a keyboard).
 */
class GateGame(
    private val config: RunConfig,
    private val onFinish: (RunResult) -> Unit,
) : ApplicationAdapter() {
    private lateinit var run: GateRun
    private lateinit var shapes: ShapeRenderer
    private lateinit var batch: SpriteBatch
    private lateinit var font: BitmapFont
    private lateinit var bigFont: BitmapFont
    private val layout = GlyphLayout()
    private val camera = OrthographicCamera()
    private val viewport = ExtendViewport(VIEW_TILES, VIEW_TILES, camera)
    private val hud = OrthographicCamera()
    private val input = Controls()
    private val effects = mutableListOf<Effect>()
    private val tmp = Vector3()

    private var startedAt = 0L
    private var endTimer = -1f
    private var reported = false
    private var shake = 0f
    private var clock = 0f
    private var freeze = 0f
    private var warned = emptySet<Int>()
    private val audio = GateAudio(config.sound, config.music)

    override fun create() {
        run = GateRun(
            GateGenerator.generate(config.seed, GateRank.entries.firstOrNull { it.name[0] == config.rank } ?: GateRank.E, config.format),
            HunterStats(config.str, config.vit, config.agi, config.sta, config.sense),
            listOf(config.skill1, config.skill2),
            threats = config.threats.map { FoeKind.valueOf(it.name) },
            difficulty = config.difficulty,
        )
        shapes = ShapeRenderer()
        batch = SpriteBatch()
        val density = max(1f, Gdx.graphics.density)
        font = BitmapFont().apply { data.setScale(density * 1.1f) }
        bigFont = BitmapFont().apply { data.setScale(density * 2f) }
        camera.position.set(run.hunter.x, run.hunter.y, 0f)
        Gdx.input.inputProcessor = input
        startedAt = TimeUtils.millis()
        audio.load()
        audio.music("gate")
    }

    override fun resize(width: Int, height: Int) {
        viewport.update(width, height)
        hud.setToOrtho(false, width.toFloat(), height.toFloat())
        input.layout(width.toFloat())
    }

    override fun render() {
        val dt = min(Gdx.graphics.deltaTime, 1 / 30f)
        clock += dt
        update(dt)

        Gdx.gl.glClearColor(BG.r, BG.g, BG.b, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)

        viewport.apply()
        shapes.projectionMatrix = camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        drawMap()
        drawTelegraphs()
        drawFoes()
        drawHunter()
        drawEffects()
        shapes.end()

        drawHud()
    }

    private fun useSkill(slot: Int) {
        val before = run.hunter.skillIn[slot]
        run.useSkill(slot)
        if (run.hunter.skillIn[slot] > before) {
            val heavy = run.skills[slot] == lvl.core.stats.Skill.GROUND_SLAM || run.skills[slot] == lvl.core.stats.Skill.CLEAVE
            audio.play(if (heavy) "boom" else "skill")
        }
    }

    /** A soft warning sound the moment an enemy starts winding up an attack. */
    private fun warnTelegraphs() {
        val winding = run.foes.filter { it.state == FoeState.WIND }.map { it.id }.toSet()
        if ((winding - warned).isNotEmpty()) audio.play("warn", volume = 0.6f)
        warned = winding
    }

    private fun update(dt: Float) {
        if (run.state == RunState.RUNNING) {
            val dir = input.direction()
            val h = run.hunter
            if (input.consumeDodge()) {
                val before = h.dodgeIn
                run.dodge(dir.x, dir.y)
                if (h.dodgeIn > before) audio.play("dodge")
            }
            if (input.consumeBash()) useSkill(0)
            if (input.consumeSlam()) useSkill(1)
            // Hit-stop: a few frames' pause on crits and kills makes hits land.
            if (freeze > 0f) freeze -= dt else run.step(dt, dir.x, dir.y)
            if (h.dashTime > 0f) effects += Effect.Ghost(h.x, h.y)
            warnTelegraphs()
            run.drainEvents().forEach(::onEvent)
            if (run.state != RunState.RUNNING) {
                endTimer = if (run.state == RunState.DEAD) 2.2f else 1.4f
                audio.stopMusic()
                audio.play(if (run.state == RunState.DEAD) "defeat" else "victory")
            }
        } else if (endTimer > 0f) {
            endTimer -= dt
            if (endTimer <= 0f && !reported) {
                reported = true
                onFinish(
                    RunResult(
                        cleared = run.state == RunState.CLEARED,
                        durationMillis = TimeUtils.timeSinceMillis(startedAt),
                        seed = config.seed,
                        rank = config.rank,
                    ),
                )
            }
        }
        effects.forEach { it.age += dt }
        effects.removeAll { it.age >= it.life }
        shake = max(0f, shake - dt)

        val h = run.hunter
        camera.position.x += (h.x - camera.position.x) * min(1f, dt * 8f)
        camera.position.y += (h.y - camera.position.y) * min(1f, dt * 8f)
        if (shake > 0f) {
            camera.position.x += MathUtils.random(-1f, 1f) * shake * 0.6f
            camera.position.y += MathUtils.random(-1f, 1f) * shake * 0.6f
        }
        camera.update()
    }

    private fun onEvent(e: CombatEvent) {
        when (e) {
            is CombatEvent.Damage -> {
                val text = if (e.crit) "CRIT ${e.amount}" else "${e.amount}"
                val color = when {
                    e.amount < 0 -> DANGER
                    e.crit -> GOLD
                    else -> TEXT
                }
                effects += Effect.Number(e.x, e.y, text, color)
                if (e.amount > 0) audio.play(if (e.crit) "crit" else "hit", pitch = MathUtils.random(0.92f, 1.08f))
                if (e.crit) freeze = max(freeze, 0.04f)
            }
            is CombatEvent.Ring -> {
                effects += Effect.Ring(e.x, e.y, e.radius, if (e.danger) DANGER else CYAN)
                if (e.danger) {
                    audio.play("impact")
                    shake = max(shake, 0.12f)
                }
            }
            is CombatEvent.Cone -> effects += Effect.Cone(e.x, e.y, e.angle)
            is CombatEvent.Slash -> effects += Effect.Slash(e.x, e.y)
            is CombatEvent.Text -> effects += Effect.Number(e.x, e.y, e.text, if (e.important) GOLD else CYAN, life = 1.4f)
            is CombatEvent.FoeDied -> {
                effects += Effect.Ring(e.x, e.y, e.radius * 2f, MUTED)
                effects += Effect.Burst(e.x, e.y, e.radius)
                audio.play("die", pitch = MathUtils.random(0.9f, 1.1f))
                // Bosses get a longer pause and a big shake.
                val big = e.radius > 1f
                freeze = max(freeze, if (big) 0.18f else 0.05f)
                if (big) shake = max(shake, 0.5f)
            }
            is CombatEvent.HunterHurt -> {
                shake = 0.25f
                audio.play("hurt")
            }
            is CombatEvent.RoomLocked -> {
                effects += Effect.Banner("[ SYSTEM ] HOSTILES DETECTED")
                audio.play("lock")
                if (run.gate.rooms[e.room].role == RoomRole.BOSS) audio.music("boss")
            }
            is CombatEvent.RoomCleared -> if (run.gate.rooms[e.room].role != RoomRole.BOSS) {
                effects += Effect.Banner("[ SYSTEM ] ROOM CLEARED")
                audio.play("clear")
            }
            CombatEvent.PortalOpened -> {
                effects += Effect.Banner("[ SYSTEM ] THE PORTAL IS OPEN")
                audio.play("portal")
                audio.music("gate")
            }
            // The buff cards are drawn from run.offer.
            CombatEvent.BoonOffered -> Unit
            CombatEvent.Healed -> effects += Effect.Banner("[ SYSTEM ] THE SHRINE RESTORES YOU")
            CombatEvent.PerfectDodge -> audio.play("perfect")
        }
    }

    // ---- world ----

    private fun drawMap() {
        val map = run.gate.map
        val halfW = viewport.worldWidth / 2 + 2
        val halfH = viewport.worldHeight / 2 + 2
        val x0 = max(0, (camera.position.x - halfW).toInt())
        val x1 = min(map.width - 1, (camera.position.x + halfW).toInt())
        val y0 = max(0, (camera.position.y - halfH).toInt())
        val y1 = min(map.height - 1, (camera.position.y + halfH).toInt())
        val locked = run.activeRoom != null
        for (y in y0..y1) for (x in x0..x1) {
            when (map[x, y]) {
                Tile.VOID -> Unit
                Tile.WALL -> {
                    shapes.color = WALL
                    shapes.rect(x.toFloat(), y.toFloat(), 1f, 1f)
                    // A thin cyan rim where a wall faces floor reads as the System's hologram edge.
                    if (map.isWalkable(x, y - 1)) {
                        shapes.color = RIM
                        shapes.rect(x.toFloat(), y.toFloat(), 1f, 0.08f)
                    }
                }
                Tile.DOOR -> {
                    shapes.color = if (locked) DOOR_LOCKED else DOOR
                    shapes.rect(x.toFloat(), y.toFloat(), 1f, 1f)
                }
                Tile.FLOOR -> {
                    shapes.color = when (run.gate.roomAt(Point(x, y))?.role) {
                        RoomRole.ELITE -> FLOOR_ELITE
                        RoomRole.BOSS -> FLOOR_BOSS
                        else -> FLOOR
                    }
                    shapes.rect(x + 0.03f, y + 0.03f, 0.94f, 0.94f)
                }
            }
        }
        // Healing shrine in the choice room.
        run.shrine?.let { s ->
            val cx = s.x + 0.5f
            val cy = s.y + 0.5f
            val k = if (run.shrineUsed) 0.25f else 0.8f + 0.2f * MathUtils.sin(clock * 2.5f)
            shapes.setColor(GOOD.r, GOOD.g, GOOD.b, 0.2f * k)
            shapes.circle(cx, cy, 1.1f, 24)
            shapes.setColor(GOOD.r, GOOD.g, GOOD.b, k)
            diamond(cx, cy, 0.4f)
        }
        // Exit portal: a dim ring until the Warden falls.
        val px = run.gate.portal.x + 0.5f
        val py = run.gate.portal.y + 0.5f
        if (run.portalOpen) {
            val pulse = 0.85f + 0.15f * MathUtils.sin(clock * 3f)
            shapes.setColor(GOLD.r, GOLD.g, GOLD.b, 0.2f)
            shapes.circle(px, py, 1.3f * pulse, 32)
            shapes.color = GOLD
            shapes.circle(px, py, 0.55f * pulse, 32)
        } else {
            shapes.setColor(GOLD.r, GOLD.g, GOLD.b, 0.12f)
            shapes.circle(px, py, 0.6f, 24)
        }
    }

    private fun drawTelegraphs() {
        for (f in run.foes) {
            if (f.state != FoeState.WIND) continue
            val k = f.windProgress
            when (f.attack) {
                FoeAttack.SLAM -> {
                    val r = f.slamRadius
                    shapes.setColor(DANGER.r, DANGER.g, DANGER.b, 0.10f)
                    shapes.circle(f.x, f.y, r, 40)
                    shapes.setColor(DANGER.r, DANGER.g, DANGER.b, 0.22f)
                    shapes.circle(f.x, f.y, r * k, 40)
                }
                FoeAttack.CAST -> {
                    // The marked circle where the blast will land.
                    shapes.setColor(CASTER.r, CASTER.g, CASTER.b, 0.12f)
                    shapes.circle(f.aimX, f.aimY, Foe.CASTER_RADIUS, 32)
                    shapes.setColor(DANGER.r, DANGER.g, DANGER.b, 0.25f)
                    shapes.circle(f.aimX, f.aimY, Foe.CASTER_RADIUS * k, 32)
                }
                FoeAttack.BITE -> {
                    shapes.setColor(DANGER.r, DANGER.g, DANGER.b, 0.2f + 0.3f * k)
                    shapes.circle(f.x, f.y, f.radius + Foe.SWARM_REACH * k, 16)
                }
                FoeAttack.LUNGE, FoeAttack.CHARGE -> {
                    val boss = f.kind.boss
                    val len = if (boss) Foe.WARDEN_CHARGE_LENGTH else Foe.SK_LUNGE_RANGE
                    val w = if (boss) f.radius * 1.6f else 0.27f
                    shapes.setColor(DANGER.r, DANGER.g, DANGER.b, 0.25f + 0.35f * k)
                    shapes.rectLine(f.x, f.y, f.x + f.aimX * len, f.y + f.aimY * len, w)
                }
                null -> Unit
            }
        }
    }

    private fun drawFoes() {
        for (f in run.foes) {
            val col = when (f.kind) {
                FoeKind.SKIRMISHER -> SKIRMISHER
                FoeKind.SWARM -> SWARM
                FoeKind.CASTER -> CASTER
                else -> BRUTE
            }
            val rise = if (f.state == FoeState.SPAWNING) 1f - (f.timer / Foe.SPAWN_TIME).coerceIn(0f, 1f) else 1f
            val r = f.radius * (0.4f + 0.6f * rise)
            // Glow, coloured outline, dark core. Stillness tints the glow cyan; Hunter's Mark adds a red halo.
            if (f.marked > 0f) {
                shapes.setColor(DANGER.r, DANGER.g, DANGER.b, 0.45f)
                shapes.circle(f.x, f.y, r * 2.1f, 24)
            }
            val glow = if (f.slowed > 0f) CYAN else col
            shapes.setColor(glow.r, glow.g, glow.b, (if (f.slowed > 0f) 0.4f else 0.18f) * rise)
            shapes.circle(f.x, f.y, r * 1.7f, 24)
            shapes.setColor(col.r, col.g, col.b, rise)
            body(f, r)
            // A white flash for a moment after each hit.
            val inner = if (f.flash > 0f) TEXT else PANEL
            shapes.setColor(inner.r, inner.g, inner.b, rise)
            body(f, r * 0.72f)
            if (f.elite) {
                shapes.setColor(GOLD.r, GOLD.g, GOLD.b, rise)
                shapes.circle(f.x, f.y, r * 0.18f, 12)
            }
            if (!f.kind.boss && f.state != FoeState.SPAWNING) {
                val bw = f.radius * 2f
                shapes.color = HP_BACK
                shapes.rect(f.x - f.radius, f.y + f.radius + 0.25f, bw, 0.1f)
                shapes.color = DANGER
                shapes.rect(f.x - f.radius, f.y + f.radius + 0.25f, bw * (f.hp.toFloat() / f.maxHp).coerceIn(0f, 1f), 0.1f)
            }
        }
    }

    private fun body(f: Foe, r: Float) {
        when (f.kind) {
            FoeKind.SKIRMISHER -> shapes.triangle(f.x, f.y + r * 1.25f, f.x + r * 1.1f, f.y - r * 0.9f, f.x - r * 1.1f, f.y - r * 0.9f)
            FoeKind.BRUTE, FoeKind.WARDEN -> shapes.rect(f.x - r, f.y - r, r * 2, r * 2)
            // A hexagon.
            FoeKind.BEHEMOTH -> shapes.circle(f.x, f.y, r * 1.1f, 6)
            FoeKind.SWARM -> shapes.circle(f.x, f.y, r, 10)
            // A diamond.
            FoeKind.CASTER -> {
                shapes.triangle(f.x, f.y + r * 1.3f, f.x + r, f.y, f.x - r, f.y)
                shapes.triangle(f.x, f.y - r * 1.3f, f.x + r, f.y, f.x - r, f.y)
            }
        }
    }

    private fun drawHunter() {
        val h = run.hunter
        val alpha = if (h.invulnerable > 0f) 0.55f else 1f
        shapes.setColor(CYAN.r, CYAN.g, CYAN.b, 0.2f * alpha)
        shapes.circle(h.x, h.y, Moves.HUNTER_RADIUS * 2.2f, 24)
        shapes.setColor(CYAN.r, CYAN.g, CYAN.b, alpha)
        shapes.circle(h.x, h.y, Moves.HUNTER_RADIUS, 24)
        val core = if (h.hurtFlash > 0f) HURT else PANEL
        shapes.setColor(core.r, core.g, core.b, alpha)
        shapes.circle(h.x, h.y, Moves.HUNTER_RADIUS * 0.72f, 24)
        shapes.color = TEXT
        shapes.rectLine(h.x + h.faceX * 0.2f, h.y + h.faceY * 0.2f, h.x + h.faceX * 0.66f, h.y + h.faceY * 0.66f, 0.07f)
    }

    private fun drawEffects() {
        for (e in effects) {
            val k = e.age / e.life
            when (e) {
                is Effect.Ring -> {
                    shapes.setColor(e.color.r, e.color.g, e.color.b, 0.35f * (1f - k))
                    shapes.circle(e.x, e.y, e.radius * (0.6f + 0.4f * k), 40)
                }
                is Effect.Cone -> {
                    val deg = MathUtils.radiansToDegrees
                    shapes.setColor(CYAN.r, CYAN.g, CYAN.b, 0.35f * (1f - k))
                    shapes.arc(e.x, e.y, Moves.BASH_RANGE, (e.angle - Moves.BASH_HALF_ANGLE) * deg, Moves.BASH_HALF_ANGLE * 2 * deg, 20)
                }
                is Effect.Slash -> {
                    shapes.setColor(TEXT.r, TEXT.g, TEXT.b, 0.6f * (1f - k))
                    shapes.circle(e.x, e.y, 0.4f * (0.5f + k), 16)
                }
                is Effect.Burst -> {
                    // Shards flying out of a dead enemy.
                    shapes.setColor(TEXT.r, TEXT.g, TEXT.b, 0.8f * (1f - k))
                    val dist = e.radius + k * (0.8f + e.radius)
                    e.angles.forEach { a ->
                        val px = e.x + MathUtils.cos(a) * dist
                        val py = e.y + MathUtils.sin(a) * dist
                        val sz = 0.12f * (1f - k) + 0.03f
                        shapes.rect(px - sz / 2, py - sz / 2, sz, sz)
                    }
                }
                is Effect.Ghost -> {
                    // A fading after-image while dashing.
                    shapes.setColor(CYAN.r, CYAN.g, CYAN.b, 0.35f * (1f - k))
                    shapes.circle(e.x, e.y, Moves.HUNTER_RADIUS * (1f - 0.3f * k), 20)
                }
                is Effect.Number, is Effect.Banner -> Unit
            }
        }
    }

    private fun diamond(cx: Float, cy: Float, r: Float) {
        shapes.triangle(cx - r, cy, cx, cy + r, cx + r, cy)
        shapes.triangle(cx - r, cy, cx, cy - r, cx + r, cy)
    }

    // ---- HUD ----

    private fun drawHud() {
        val w = hud.viewportWidth
        val hgt = hud.viewportHeight
        val d = max(1f, Gdx.graphics.density)
        val pad = PAD * d
        val h = run.hunter

        shapes.projectionMatrix = hud.combined
        // A SpriteBatch turns blending off when it ends; the HUD's see-through layers need it back on.
        Gdx.gl.glEnable(GL20.GL_BLEND)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        if (run.slowMotion > 0f) {
            shapes.setColor(CYAN.r, CYAN.g, CYAN.b, 0.06f)
            shapes.rect(0f, 0f, w, hgt)
        }
        // HP and energy, top left.
        val barW = min(w * 0.42f, 220f * d)
        val barH = 8f * d
        val top = hgt - pad - 44f * d
        shapes.color = HP_BACK
        shapes.rect(pad, top, barW, barH)
        shapes.color = if (h.hp < run.derived.maxHp * 0.3f) DANGER else GOOD
        shapes.rect(pad, top, barW * (h.hp / run.derived.maxHp).coerceIn(0f, 1f), barH)
        shapes.color = HP_BACK
        shapes.rect(pad, top - barH * 1.8f, barW, barH * 0.7f)
        shapes.color = CYAN
        shapes.rect(pad, top - barH * 1.8f, barW * (h.energy / Moves.MAX_ENERGY), barH * 0.7f)

        // Boss bar.
        val boss = run.foes.firstOrNull { it.kind.boss }
        val bossY = top - 40f * d
        if (boss != null) {
            val bw = w * 0.6f
            shapes.color = HP_BACK
            shapes.rect((w - bw) / 2, bossY, bw, barH)
            shapes.color = BRUTE
            shapes.rect((w - bw) / 2, bossY, bw * (boss.hp.toFloat() / boss.maxHp).coerceIn(0f, 1f), barH)
        }
        input.drawButtons(shapes, h)
        input.drawStick(shapes)
        if (run.state == RunState.DEAD) {
            shapes.setColor(0f, 0f, 0f, 0.55f)
            shapes.rect(0f, 0f, w, hgt)
        }
        run.offer?.let { offer ->
            // Tower: dim the floor and show the three buffs as cards.
            shapes.setColor(BG.r, BG.g, BG.b, 0.85f)
            shapes.rect(0f, 0f, w, hgt)
            boonCards(w, hgt).forEach { r ->
                shapes.color = PANEL
                shapes.rect(r.x, r.y, r.width, r.height)
                shapes.setColor(CYAN.r, CYAN.g, CYAN.b, 0.9f)
                shapes.rect(r.x, r.y, r.width, 3f * d)
            }
        }
        shapes.end()

        batch.projectionMatrix = hud.combined
        batch.begin()
        val room = run.roomOfHunter()
        val where = room?.let { "ROOM ${it.index + 1}/${run.gate.rooms.size} ${it.role.name}" } ?: ""
        font.color = MUTED
        val title = if (run.gate.format == GateFormat.GATE) "GATE" else run.gate.format.name
        font.draw(batch, "[ SYSTEM ]  ${run.gate.rank}-RANK $title   $where", pad, hgt - pad)
        font.color = TEXT
        font.draw(batch, "HP ${h.hp.toInt()} / ${run.derived.maxHp}", pad + barW + 10f * d, top + barH)
        val secs = run.time.toInt()
        font.draw(batch, "%d:%02d".format(secs / 60, secs % 60), w - pad - 60f * d, hgt - pad)
        if (boss != null) {
            font.color = BRUTE
            centered(font, "THE ${boss.kind.name}", w / 2, bossY + barH + font.lineHeight)
        }
        input.drawLabels(font)

        // Floating numbers and System banners.
        var bannerY = hgt * 0.72f
        for (e in effects) {
            val k = e.age / e.life
            when (e) {
                is Effect.Number -> {
                    tmp.set(e.x, e.y + k * 0.9f, 0f)
                    viewport.project(tmp)
                    font.setColor(e.color.r, e.color.g, e.color.b, 1f - k)
                    centered(font, e.text, tmp.x, tmp.y)
                }
                // Banners would sit on top of the Tower buff cards.
                is Effect.Banner -> if (run.offer == null) {
                    font.setColor(CYAN.r, CYAN.g, CYAN.b, 1f - k * k)
                    centered(font, e.text, w / 2, bannerY)
                    bannerY -= font.lineHeight * 1.4f
                }
                else -> Unit
            }
        }
        when (run.state) {
            RunState.DEAD -> {
                bigFont.color = DANGER
                centered(bigFont, "YOU FELL", w / 2, hgt * 0.55f)
                font.color = MUTED
                centered(font, "This run's loot is lost. Your training isn't.", w / 2, hgt * 0.55f - bigFont.lineHeight * 1.2f)
            }
            RunState.CLEARED -> {
                bigFont.color = GOLD
                centered(bigFont, "GATE CLEARED", w / 2, hgt * 0.55f)
            }
            RunState.RUNNING -> Unit
        }
        run.offer?.let { offer ->
            font.color = CYAN
            centered(font, "[ SYSTEM ]  FLOOR CLEARED", w / 2, hgt * 0.7f)
            font.color = MUTED
            centered(font, "Choose a buff for the rest of this climb", w / 2, hgt * 0.7f - font.lineHeight * 1.3f)
            boonCards(w, hgt).zip(offer).forEach { (r, boon) ->
                font.color = GOLD
                centered(font, boon.title.uppercase(), r.x + r.width / 2, r.y + r.height * 0.68f)
                font.color = MUTED
                centered(font, boon.text, r.x + r.width / 2, r.y + r.height * 0.36f)
            }
        }
        batch.end()
    }

    private fun pick(index: Int) {
        run.choose(index)
        audio.play("boon")
    }

    /** Where the three Tower buff cards sit, stacked in the middle of the screen. */
    private fun boonCards(w: Float, h: Float): List<Rectangle> {
        val cw = w * 0.84f
        val ch = h * 0.13f
        val gap = h * 0.025f
        val top = h * 0.62f
        return (0..2).map { i -> Rectangle((w - cw) / 2, top - (i + 1) * ch - i * gap, cw, ch) }
    }

    private fun centered(f: BitmapFont, text: String, x: Float, y: Float) {
        layout.setText(f, text)
        f.draw(batch, layout, x - layout.width / 2, y)
    }

    override fun dispose() {
        audio.dispose()
        shapes.dispose()
        batch.dispose()
        font.dispose()
        bigFont.dispose()
    }

    private sealed class Effect(val life: Float) {
        var age = 0f

        class Ring(val x: Float, val y: Float, val radius: Float, val color: Color) : Effect(0.4f)
        class Cone(val x: Float, val y: Float, val angle: Float) : Effect(0.25f)
        class Slash(val x: Float, val y: Float) : Effect(0.15f)
        class Number(val x: Float, val y: Float, val text: String, val color: Color, life: Float = 0.8f) : Effect(life)
        class Banner(val text: String) : Effect(1.8f)
        class Burst(val x: Float, val y: Float, val radius: Float) : Effect(0.45f) {
            val angles = FloatArray(10) { it * MathUtils.PI2 / 10 + MathUtils.random(-0.25f, 0.25f) }
        }
        class Ghost(val x: Float, val y: Float) : Effect(0.2f)
    }

    /** Floating stick on the left, three skill buttons on the right; keyboard for the emulator. */
    private inner class Controls : InputAdapter() {
        private var stickPointer = -1
        private val origin = Vector2()
        private val current = Vector2()
        private val out = Vector2()
        private val knob = Vector2()
        private val buttons = listOf(Button("DODGE"), Button(config.skill1.short), Button(config.skill2.short))
        private var dodge = false
        private var bash = false
        private var slam = false
        private val stickMax get() = 50f * max(1f, Gdx.graphics.density)

        fun layout(w: Float) {
            val b = 34f * max(1f, Gdx.graphics.density)
            buttons[0].set(w - b * 1.9f, b * 1.9f, b * 1.25f)
            buttons[1].set(w - b * 4.4f, b * 1.4f, b * 0.95f)
            buttons[2].set(w - b * 1.6f, b * 4.4f, b * 0.95f)
        }

        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            val x = screenX.toFloat()
            val y = Gdx.graphics.height - screenY.toFloat()
            if (run.offer != null) {
                tmp.set(screenX.toFloat(), screenY.toFloat(), 0f)
                hud.unproject(tmp)
                boonCards(hud.viewportWidth, hud.viewportHeight).indexOfFirst { it.contains(tmp.x, tmp.y) }
                    .takeIf { it >= 0 }?.let(::pick)
                stickPointer = -1
                return true
            }
            buttons.forEachIndexed { i, b ->
                if (b.contains(x, y)) {
                    when (i) {
                        0 -> dodge = true
                        1 -> bash = true
                        else -> slam = true
                    }
                    b.pressed = 0.12f
                    return true
                }
            }
            if (stickPointer != -1 || x > Gdx.graphics.width * 0.6f) return false
            stickPointer = pointer
            origin.set(x, y)
            current.set(origin)
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != stickPointer) return false
            current.set(screenX.toFloat(), Gdx.graphics.height - screenY.toFloat())
            return true
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != stickPointer) return false
            stickPointer = -1
            return true
        }

        override fun touchCancelled(screenX: Int, screenY: Int, pointer: Int, button: Int) =
            touchUp(screenX, screenY, pointer, button)

        override fun keyDown(keycode: Int): Boolean {
            if (run.offer != null) {
                when (keycode) {
                    Input.Keys.NUM_1 -> pick(0)
                    Input.Keys.NUM_2 -> pick(1)
                    Input.Keys.NUM_3 -> pick(2)
                    else -> return false
                }
                return true
            }
            when (keycode) {
                Input.Keys.SPACE -> dodge = true
                Input.Keys.J -> bash = true
                Input.Keys.K -> slam = true
                else -> return false
            }
            return true
        }

        fun consumeDodge() = dodge.also { dodge = false }
        fun consumeBash() = bash.also { bash = false }
        fun consumeSlam() = slam.also { slam = false }

        fun direction(): Vector2 {
            out.setZero()
            if (stickPointer != -1) {
                out.set(current).sub(origin)
                val len = out.len()
                // Small dead zone, then full speed at stickMax.
                if (len < stickMax * 0.15f) out.setZero() else out.scl(min(1f, len / stickMax) / len)
            }
            val k = Gdx.input
            if (k.isKeyPressed(Input.Keys.A) || k.isKeyPressed(Input.Keys.LEFT)) out.x -= 1f
            if (k.isKeyPressed(Input.Keys.D) || k.isKeyPressed(Input.Keys.RIGHT)) out.x += 1f
            if (k.isKeyPressed(Input.Keys.W) || k.isKeyPressed(Input.Keys.UP)) out.y += 1f
            if (k.isKeyPressed(Input.Keys.S) || k.isKeyPressed(Input.Keys.DOWN)) out.y -= 1f
            return out.limit(1f)
        }

        fun drawStick(shapes: ShapeRenderer) {
            if (stickPointer == -1) return
            shapes.setColor(CYAN.r, CYAN.g, CYAN.b, 0.12f)
            shapes.circle(origin.x, origin.y, stickMax, 40)
            knob.set(current).sub(origin).limit(stickMax).add(origin)
            shapes.setColor(CYAN.r, CYAN.g, CYAN.b, 0.5f)
            shapes.circle(knob.x, knob.y, stickMax * 0.4f, 24)
        }

        /** Each button shows its cooldown as a sweep, and dims when you lack the energy. */
        fun drawButtons(shapes: ShapeRenderer, h: Hunter) {
            val dt = Gdx.graphics.deltaTime
            val cooldowns = floatArrayOf(
                h.dodgeIn / run.derived.dodgeCooldown,
                h.skillIn[0] / run.skills[0].cooldown,
                h.skillIn[1] / run.skills[1].cooldown,
            )
            val affordable = booleanArrayOf(true, h.energy >= run.skills[0].cost, h.energy >= run.skills[1].cost)
            buttons.forEachIndexed { i, b ->
                b.pressed -= dt
                val cd = cooldowns[i]
                val ready = cd <= 0f && affordable[i]
                shapes.setColor(PANEL.r, PANEL.g, PANEL.b, 0.85f)
                shapes.circle(b.x, b.y, b.r, 36)
                shapes.setColor(CYAN.r, CYAN.g, CYAN.b, if (!ready) 0.1f else if (b.pressed > 0f) 0.6f else 0.32f)
                shapes.circle(b.x, b.y, b.r * 0.92f, 36)
                if (cd > 0f) {
                    shapes.setColor(0f, 0f, 0f, 0.45f)
                    shapes.arc(b.x, b.y, b.r * 0.92f, 90f, 360f * cd.coerceIn(0f, 1f), 36)
                }
            }
        }

        fun drawLabels(font: BitmapFont) {
            font.color = TEXT
            buttons.forEach { b -> centered(font, b.label, b.x, b.y + font.capHeight / 2) }
        }
    }

    private class Button(val label: String) {
        var x = 0f
        var y = 0f
        var r = 0f
        var pressed = 0f

        fun set(x: Float, y: Float, r: Float) {
            this.x = x
            this.y = y
            this.r = r
        }

        fun contains(px: Float, py: Float) = Vector2.dst(px, py, x, y) <= r * 1.15f
    }

    private companion object {
        const val VIEW_TILES = 15f
        const val PAD = 16f

        // System palette, from the chosen demo.
        val BG: Color = Color.valueOf("0A0F18")
        val PANEL: Color = Color.valueOf("0D1626")
        val FLOOR: Color = Color.valueOf("0D1626")
        val FLOOR_ELITE: Color = Color.valueOf("1A1420")
        val FLOOR_BOSS: Color = Color.valueOf("16122A")
        val DOOR: Color = Color.valueOf("12304A")
        val DOOR_LOCKED: Color = Color.valueOf("5A1E26")
        val WALL: Color = Color.valueOf("1B2A40")
        val RIM: Color = Color.valueOf("4FC3F7").apply { a = 0.45f }
        val CYAN: Color = Color.valueOf("4FC3F7")
        val GOLD: Color = Color.valueOf("FFC857")
        val DANGER: Color = Color.valueOf("FF6B6B")
        val GOOD: Color = Color.valueOf("6EE7A8")
        val TEXT: Color = Color.valueOf("E6F1FF")
        val MUTED: Color = Color.valueOf("8BA3C0")
        val BRUTE: Color = Color.valueOf("FF8A5B")
        val SKIRMISHER: Color = Color.valueOf("B78BFF")
        val SWARM: Color = Color.valueOf("8BE36A")
        val CASTER: Color = Color.valueOf("FF6FD8")
        val HP_BACK: Color = Color.valueOf("2A1416")
        val HURT: Color = Color.valueOf("3A1A22")
    }
}
