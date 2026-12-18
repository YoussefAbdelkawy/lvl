package lvl.game.core

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MovementTest {
    private val gate = GateGenerator.generate(42)
    private val map = gate.map
    private val r = 0.4f

    @Test
    fun hunterStartsOnOpenFloor() {
        assertThat(Movement.blocked(map, gate.start.x + 0.5f, gate.start.y + 0.5f, r)).isFalse()
    }

    @Test
    fun wallsStopTheHunterAndItSlidesAlongThem() {
        var x = gate.start.x + 0.5f
        var y = gate.start.y + 0.5f
        // Push diagonally for a long time: never inside a wall, and it ends up somewhere else.
        repeat(2_000) {
            val (nx, ny) = Movement.move(map, x, y, 0.2f, 0.13f, r)
            x = nx; y = ny
            assertThat(Movement.blocked(map, x, y, r)).isFalse()
        }
        assertThat(x).isGreaterThan(gate.start.x + 0.5f)
    }

    @Test
    fun cannotLeaveTheMapInAnyDirection() {
        listOf(1f to 0f, -1f to 0f, 0f to 1f, 0f to -1f).forEach { (dx, dy) ->
            var x = gate.start.x + 0.5f
            var y = gate.start.y + 0.5f
            repeat(1_000) { Movement.move(map, x, y, dx * 0.25f, dy * 0.25f, r).let { x = it.first; y = it.second } }
            assertThat(map.isWalkable(x.toInt(), y.toInt())).isTrue()
        }
    }

    @Test
    fun agilityRaisesSpeedWithACap() {
        assertThat(Movement.speed(22)).isGreaterThan(Movement.speed(8))
        assertThat(Movement.speed(1_000)).isEqualTo(9f)
        assertThat(Movement.speed(-5)).isEqualTo(Movement.speed(0))
    }
}
