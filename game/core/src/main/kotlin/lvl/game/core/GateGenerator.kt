package lvl.game.core

import kotlin.random.Random
import lvl.core.stats.GateFormat

/**
 * Builds a gate from a seed. Same seed and rank, same gate, so friends can race the same layout later.
 *
 * 1. A self-avoiding random walk places one room per beat on a coarse grid.
 * 2. Each room takes a random hand-built template for its role, centred in its grid column and row.
 * 3. A 3-wide corridor joins each room to the next; where it meets a room it becomes a door.
 * 4. Every empty tile touching floor becomes wall.
 *
 * The result is a single path with no dead ends, which suits a 3–8 minute run.
 */
object GateGenerator {
    val BEATS = listOf(RoomRole.ENTRANCE, RoomRole.FIGHT, RoomRole.CHOICE, RoomRole.FIGHT, RoomRole.ELITE, RoomRole.BOSS)

    /**
     * Each format's beats. A Hunt is a warm-up room and the big monster; the Awakening is short and guided; a Tower
     * is 5 to 7 floors (fights, then an elite floor and the Warden) with a buff to pick after each.
     */
    fun beats(format: GateFormat, seed: Long = 0): List<RoomRole> = when (format) {
        GateFormat.GATE -> BEATS
        GateFormat.TOWER -> {
            val floors = 5 + Math.floorMod(seed, 3L).toInt()
            listOf(RoomRole.ENTRANCE) + List(floors - 2) { RoomRole.FIGHT } + listOf(RoomRole.ELITE, RoomRole.BOSS)
        }
        GateFormat.HUNT -> listOf(RoomRole.ENTRANCE, RoomRole.FIGHT, RoomRole.BOSS)
        GateFormat.AWAKENING -> listOf(RoomRole.ENTRANCE, RoomRole.FIGHT, RoomRole.FIGHT, RoomRole.BOSS)
    }

    /** Space between neighbouring rooms' floors: a wall each side and a corridor of at least 4 tiles. */
    private const val GAP = 6
    private const val MARGIN = 1
    private const val CORRIDOR_HALF_WIDTH = 1

    fun generate(seed: Long, rank: GateRank = GateRank.E, format: GateFormat = GateFormat.GATE): Gate {
        val rng = Random(seed)
        val beats = beats(format, seed)
        val cells = walk(rng, beats.size)
        val templates = beats.map { RoomTemplates.forRole(it).random(rng) }
        // Each grid column is as wide as its widest room plus GAP, each row as tall as its tallest, so corridors
        // stay short. Rooms are centred in their column and row, which keeps neighbours' centres on one axis.
        val colWidth = IntArray(cells.maxOf { it.x } + 1)
        val rowHeight = IntArray(cells.maxOf { it.y } + 1)
        cells.forEachIndexed { i, c ->
            colWidth[c.x] = maxOf(colWidth[c.x], templates[i].width + GAP)
            rowHeight[c.y] = maxOf(rowHeight[c.y], templates[i].height + GAP)
        }
        val colStart = colWidth.runningFold(MARGIN) { acc, w -> acc + w }
        val rowStart = rowHeight.runningFold(MARGIN) { acc, h -> acc + h }
        val map = TileMap(colStart.last() + MARGIN, rowStart.last() + MARGIN)

        var start: Point? = null
        var portal: Point? = null
        val rooms = cells.mapIndexed { i, cell ->
            val role = beats[i]
            val template = templates[i]
            val ox = colStart[cell.x] + (colWidth[cell.x] - template.width) / 2
            val oy = rowStart[cell.y] + (rowHeight[cell.y] - template.height) / 2
            val spawns = mutableListOf<Point>()
            for (ty in 0 until template.height) for (tx in 0 until template.width) {
                val x = ox + tx
                val y = oy + ty
                when (template.at(tx, ty)) {
                    '#' -> map[x, y] = Tile.WALL
                    else -> map[x, y] = Tile.FLOOR
                }
                when (template.at(tx, ty)) {
                    'S' -> spawns += Point(x, y)
                    '@' -> start = Point(x, y)
                    'P' -> portal = Point(x, y)
                }
            }
            Room(i, role, template.name, Bounds(ox, oy, template.width, template.height), spawns)
        }

        for (i in 0 until rooms.size - 1) carveCorridor(map, rooms[i].bounds, rooms[i + 1].bounds)
        addWalls(map)

        return Gate(
            seed = seed,
            rank = rank,
            format = format,
            map = map,
            rooms = rooms,
            start = checkNotNull(start) { "entrance templates need an @" },
            portal = checkNotNull(portal) { "boss templates need a P" },
        )
    }

    /** Self-avoiding walk of [n] cells, shifted so the smallest coordinates are 0. */
    private fun walk(rng: Random, n: Int): List<Point> {
        val dirs = listOf(Point(1, 0), Point(-1, 0), Point(0, 1), Point(0, -1))
        repeat(100) {
            val path = mutableListOf(Point(0, 0))
            while (path.size < n) {
                val last = path.last()
                val options = dirs.map { Point(last.x + it.x, last.y + it.y) }.filter { it !in path }
                if (options.isEmpty()) break
                path += options.random(rng)
            }
            if (path.size == n) {
                val minX = path.minOf { it.x }
                val minY = path.minOf { it.y }
                return path.map { Point(it.x - minX, it.y - minY) }
            }
        }
        // A 6-step self-avoiding walk practically never traps itself 100 times; fall back to a straight line.
        return (0 until n).map { Point(it, 0) }
    }

    private fun carveCorridor(map: TileMap, a: Bounds, b: Bounds) {
        val ax = a.x + a.width / 2
        val ay = a.y + a.height / 2
        val bx = b.x + b.width / 2
        val by = b.y + b.height / 2
        // Rooms sit in neighbouring cells and are centred in them, so their centres share one axis.
        val horizontal = ay == by
        val range = if (horizontal) minOf(ax, bx)..maxOf(ax, bx) else minOf(ay, by)..maxOf(ay, by)
        for (t in range) for (w in -CORRIDOR_HALF_WIDTH..CORRIDOR_HALF_WIDTH) {
            val p = if (horizontal) Point(t, ay + w) else Point(ax + w, t)
            if (p in a || p in b) continue
            val touchesRoom = if (horizontal) {
                Point(t - 1, p.y).let { it in a || it in b } || Point(t + 1, p.y).let { it in a || it in b }
            } else {
                Point(p.x, t - 1).let { it in a || it in b } || Point(p.x, t + 1).let { it in a || it in b }
            }
            map[p.x, p.y] = if (touchesRoom) Tile.DOOR else Tile.FLOOR
        }
    }

    private fun addWalls(map: TileMap) {
        for (y in 0 until map.height) for (x in 0 until map.width) {
            if (map[x, y] != Tile.VOID) continue
            val nearFloor = (-1..1).any { dy -> (-1..1).any { dx -> map.isWalkable(x + dx, y + dy) } }
            if (nearFloor) map[x, y] = Tile.WALL
        }
    }
}
