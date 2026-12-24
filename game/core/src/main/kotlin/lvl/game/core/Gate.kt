package lvl.game.core

import lvl.core.stats.GateFormat

/** A tile position. y grows upwards, the same way libGDX world space does. */
data class Point(val x: Int, val y: Int)

data class Bounds(val x: Int, val y: Int, val width: Int, val height: Int) {
    val right get() = x + width - 1
    val top get() = y + height - 1
    operator fun contains(p: Point) = p.x in x..right && p.y in y..top
}

enum class Tile(val walkable: Boolean) {
    VOID(false),
    WALL(false),
    FLOOR(true),

    /** Where a corridor meets a room. Combat (M2) locks these while a fight room is active. */
    DOOR(true),
}

/** The spec's beat order: entrance → fight → choice → fight → elite → boss. */
enum class RoomRole { ENTRANCE, FIGHT, CHOICE, ELITE, BOSS }

/** Gate ranks E to S. Phase 2 ships E to C. */
enum class GateRank { E, D, C, B, A, S }

class TileMap(val width: Int, val height: Int) {
    private val tiles = Array(width * height) { Tile.VOID }

    operator fun get(x: Int, y: Int): Tile =
        if (x in 0 until width && y in 0 until height) tiles[y * width + x] else Tile.VOID

    operator fun get(p: Point) = get(p.x, p.y)

    internal operator fun set(x: Int, y: Int, tile: Tile) {
        if (x in 0 until width && y in 0 until height) tiles[y * width + x] = tile
    }

    fun isWalkable(x: Int, y: Int) = get(x, y).walkable

    /** Text dump, top row first. Handy in tests and bug reports. */
    fun render(): String = buildString {
        for (y in height - 1 downTo 0) {
            for (x in 0 until width) append(
                when (get(x, y)) {
                    Tile.VOID -> ' '
                    Tile.WALL -> '#'
                    Tile.FLOOR -> '.'
                    Tile.DOOR -> '+'
                },
            )
            append('\n')
        }
    }
}

data class Room(
    val index: Int,
    val role: RoomRole,
    val template: String,
    /** The room's floor area, walls not included. */
    val bounds: Bounds,
    /** Enemy spawn points for M2. */
    val spawns: List<Point>,
)

class Gate(
    val seed: Long,
    val rank: GateRank,
    val format: GateFormat = GateFormat.GATE,
    val map: TileMap,
    val rooms: List<Room>,
    /** Where the hunter appears. */
    val start: Point,
    /** Stepping here clears the gate (opens after the boss in M2). */
    val portal: Point,
) {
    fun roomAt(p: Point): Room? = rooms.firstOrNull { p in it.bounds }
}
