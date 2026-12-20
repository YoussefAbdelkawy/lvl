package lvl.game.core

import kotlin.math.floor
import kotlin.math.min

/**
 * Hunter movement on the tile grid, in tile units. Tile (x, y) covers [x, x+1) × [y, y+1).
 * The hunter is treated as a square of half-size [radius] for collisions, which feels right at this scale
 * and lets the hunter slide along walls.
 */
object Movement {
    private const val EPS = 1e-3f

    /** Tiles per second. Matches the demo's `140 + AGI × 5` px/s at its scale of about 30 px per tile. */
    fun speed(agi: Int): Float = min(9f, 4.5f + agi.coerceAtLeast(0) * 0.15f)

    fun blocked(map: TileMap, cx: Float, cy: Float, radius: Float): Boolean = blocked(map::isWalkable, cx, cy, radius)

    fun move(map: TileMap, x: Float, y: Float, dx: Float, dy: Float, radius: Float): Pair<Float, Float> =
        move(map::isWalkable, x, y, dx, dy, radius)

    /** [walkable] lets a run lock doors during a fight without touching the map. */
    fun blocked(walkable: (Int, Int) -> Boolean, cx: Float, cy: Float, radius: Float): Boolean {
        val x0 = floor(cx - radius).toInt()
        val x1 = floor(cx + radius - EPS).toInt()
        val y0 = floor(cy - radius).toInt()
        val y1 = floor(cy + radius - EPS).toInt()
        for (y in y0..y1) for (x in x0..x1) if (!walkable(x, y)) return true
        return false
    }

    /** Moves by (dx, dy), one axis at a time, stopping flush against walls. Returns the new centre. */
    fun move(walkable: (Int, Int) -> Boolean, x: Float, y: Float, dx: Float, dy: Float, radius: Float): Pair<Float, Float> {
        var nx = x + dx
        if (blocked(walkable, nx, y, radius)) {
            nx = if (dx > 0) floor(nx + radius) - radius - EPS else floor(nx - radius) + 1 + radius + EPS
            if (blocked(walkable, nx, y, radius)) nx = x
        }
        var ny = y + dy
        if (blocked(walkable, nx, ny, radius)) {
            ny = if (dy > 0) floor(ny + radius) - radius - EPS else floor(ny - radius) + 1 + radius + EPS
            if (blocked(walkable, nx, ny, radius)) ny = y
        }
        return nx to ny
    }
}
