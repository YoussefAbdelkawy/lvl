package lvl.game.core

import com.badlogic.gdx.ai.pfa.Connection
import com.badlogic.gdx.ai.pfa.DefaultGraphPath
import com.badlogic.gdx.ai.pfa.Heuristic
import com.badlogic.gdx.ai.pfa.indexed.IndexedAStarPathFinder
import com.badlogic.gdx.ai.pfa.indexed.IndexedGraph
import com.badlogic.gdx.utils.Array as GdxArray
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Enemy navigation on the tile grid, using gdx-ai's indexed A* (Apache-2.0). Eight-way moves, and a diagonal only
 * when both side tiles are open, so enemies don't clip pillar corners.
 */
class Pathing(private val map: TileMap) {
    class Node(val x: Int, val y: Int, val index: Int) {
        val links = GdxArray<Connection<Node>>(8)
    }

    private class Link(private val from: Node, private val to: Node, private val cost: Float) : Connection<Node> {
        override fun getCost() = cost
        override fun getFromNode() = from
        override fun getToNode() = to
    }

    private val nodes = arrayOfNulls<Node>(map.width * map.height)

    private val graph = object : IndexedGraph<Node> {
        override fun getIndex(node: Node) = node.index
        override fun getNodeCount() = nodes.size
        override fun getConnections(fromNode: Node) = fromNode.links
    }

    private val heuristic = Heuristic<Node> { a, b ->
        // Octile distance: exact for 8-way moves with diagonal cost √2.
        val dx = abs(a.x - b.x).toFloat()
        val dy = abs(a.y - b.y).toFloat()
        max(dx, dy) + (DIAGONAL - 1f) * min(dx, dy)
    }

    private val finder: IndexedAStarPathFinder<Node>
    private val path = DefaultGraphPath<Node>()

    init {
        for (y in 0 until map.height) for (x in 0 until map.width) {
            if (map.isWalkable(x, y)) nodes[y * map.width + x] = Node(x, y, y * map.width + x)
        }
        for (n in nodes) {
            if (n == null) continue
            for (dy in -1..1) for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val to = node(n.x + dx, n.y + dy) ?: continue
                if (dx != 0 && dy != 0 && (node(n.x + dx, n.y) == null || node(n.x, n.y + dy) == null)) continue
                n.links.add(Link(n, to, if (dx != 0 && dy != 0) DIAGONAL else 1f))
            }
        }
        finder = IndexedAStarPathFinder(graph)
    }

    private fun node(x: Int, y: Int): Node? =
        if (x in 0 until map.width && y in 0 until map.height) nodes[y * map.width + x] else null

    /**
     * The tile centre to head for next on the way from (fx, fy) to (tx, ty), or null when there's no path.
     * Skips ahead along the path while the straight line stays clear, so movement doesn't zig-zag tile by tile.
     */
    fun nextWaypoint(fx: Float, fy: Float, tx: Float, ty: Float, radius: Float): Pair<Float, Float>? {
        val start = node(floor(fx).toInt(), floor(fy).toInt()) ?: return null
        val end = node(floor(tx).toInt(), floor(ty).toInt()) ?: return null
        if (start === end) return tx to ty
        path.clear()
        if (!finder.searchNodePath(start, end, heuristic, path) || path.count < 2) return null
        var best = path[1]
        for (i in 2 until path.count) {
            val n = path[i]
            if (clearLine(fx, fy, n.x + 0.5f, n.y + 0.5f, radius)) best = n else break
        }
        return if (best === end) tx to ty else best.x + 0.5f to best.y + 0.5f
    }

    /** True when a body of [radius] can slide straight from one point to the other. */
    fun clearLine(x0: Float, y0: Float, x1: Float, y1: Float, radius: Float): Boolean {
        val len = hypot(x1 - x0, y1 - y0)
        val steps = max(1, (len / 0.25f).toInt())
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            if (Movement.blocked(map, x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, radius)) return false
        }
        return true
    }

    private companion object {
        const val DIAGONAL = 1.4142135f
    }
}
