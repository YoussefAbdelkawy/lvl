package lvl.game.core

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GateGeneratorTest {
    private val seeds = (0L until 500L)

    @Test
    fun sameSeedSameGate() {
        val a = GateGenerator.generate(1234)
        val b = GateGenerator.generate(1234)
        assertThat(a.map.render()).isEqualTo(b.map.render())
        assertThat(a.rooms).isEqualTo(b.rooms)
    }

    @Test
    fun differentSeedsGiveDifferentLayouts() {
        val layouts = seeds.take(50).map { GateGenerator.generate(it).map.render() }.toSet()
        assertThat(layouts.size).isGreaterThan(40)
    }

    @Test
    fun roomsFollowTheBeatOrder() {
        seeds.forEach { seed ->
            val gate = GateGenerator.generate(seed)
            assertThat(gate.rooms.map { it.role }).isEqualTo(GateGenerator.BEATS)
            assertThat(gate.roomAt(gate.start)?.role).isEqualTo(RoomRole.ENTRANCE)
            assertThat(gate.roomAt(gate.portal)?.role).isEqualTo(RoomRole.BOSS)
        }
    }

    @Test
    fun portalIsReachableFromStartThroughEveryRoom() {
        seeds.forEach { seed ->
            val gate = GateGenerator.generate(seed)
            val reached = flood(gate.map, gate.start)
            assertThat(reached).contains(gate.portal)
            gate.rooms.forEach { room ->
                assertThat(reached.any { it in room.bounds }).isTrue()
                room.spawns.forEach { assertThat(reached).contains(it) }
            }
        }
    }

    @Test
    fun walkableAreaIsSealedByWalls() {
        seeds.forEach { seed ->
            val map = GateGenerator.generate(seed).map
            for (y in 0 until map.height) for (x in 0 until map.width) {
                if (!map.isWalkable(x, y)) continue
                for (dy in -1..1) for (dx in -1..1) {
                    assertThat(map[x + dx, y + dy]).isNotEqualTo(Tile.VOID)
                }
            }
        }
    }

    @Test
    fun everyRoomAfterTheEntranceHasADoor() {
        val gate = GateGenerator.generate(7)
        gate.rooms.forEach { room ->
            val b = room.bounds
            val ring = (b.x - 1..b.right + 1).flatMap { x -> listOf(Point(x, b.y - 1), Point(x, b.top + 1)) } +
                (b.y..b.top).flatMap { y -> listOf(Point(b.x - 1, y), Point(b.right + 1, y)) }
            assertThat(ring.any { gate.map[it] == Tile.DOOR }).isTrue()
        }
    }

    @Test
    fun templatesLeaveTheirEdgeMiddlesOpenForDoors() {
        RoomTemplates.all.forEach { t ->
            val mx = t.width / 2
            val my = t.height / 2
            for (d in -1..1) {
                listOf(t.at(mx + d, 0), t.at(mx + d, t.height - 1), t.at(0, my + d), t.at(t.width - 1, my + d))
                    .forEach { assertThat(it).isNotEqualTo('#') }
            }
        }
    }

    @Test
    fun everyRoleHasTemplatesAndTheRightMarkers() {
        RoomRole.entries.forEach { assertThat(RoomTemplates.forRole(it)).isNotEmpty() }
        RoomTemplates.forRole(RoomRole.ENTRANCE).forEach { t -> assertThat(t.lines.joinToString("").count { it == '@' }).isEqualTo(1) }
        RoomTemplates.forRole(RoomRole.BOSS).forEach { t -> assertThat(t.lines.joinToString("").count { it == 'P' }).isEqualTo(1) }
        listOf(RoomRole.FIGHT, RoomRole.ELITE, RoomRole.BOSS).flatMap { RoomTemplates.forRole(it) }
            .forEach { t -> assertThat(t.lines.joinToString("")).contains("S") }
    }

    private fun flood(map: TileMap, from: Point): Set<Point> {
        val seen = mutableSetOf(from)
        val queue = ArrayDeque(listOf(from))
        while (queue.isNotEmpty()) {
            val p = queue.removeFirst()
            listOf(Point(p.x + 1, p.y), Point(p.x - 1, p.y), Point(p.x, p.y + 1), Point(p.x, p.y - 1))
                .filter { map.isWalkable(it.x, it.y) && seen.add(it) }
                .forEach { queue.addLast(it) }
        }
        return seen
    }
}
