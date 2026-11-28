package lvl.core.data

import com.google.common.truth.Truth.assertThat
import lvl.core.model.SetType
import lvl.core.model.Workout
import lvl.core.model.WorkoutSet
import lvl.core.model.WorkoutSource
import lvl.core.model.WorkoutStatus
import org.junit.Test

class HistoryTest {
    private fun w(id: String, at: Long, source: WorkoutSource, vararg sets: WorkoutSet) = LoggedWorkout(
        Workout(id, null, null, id, at, at + 1, "UTC", source, WorkoutStatus.FINISHED), sets.toList(),
    )
    private fun s(ex: String, kg: Double, reps: Int, type: SetType = SetType.WORKING) =
        WorkoutSet("$ex$kg$reps$type", "w", 0, 0, ex, type, reps, kg, done = true)

    private val history = listOf(
        w("a", 1, WorkoutSource.LIVE, s("bench", 40.0, 10, SetType.WARMUP), s("bench", 100.0, 5), s("bench", 90.0, 8)),
        w("b", 2, WorkoutSource.IMPORT, s("bench", 105.0, 3), s("squat", 140.0, 5)),
        w("c", 3, WorkoutSource.PLANNED, s("bench", 200.0, 10)),
    )

    @Test fun progressIsTheBestE1rmPerWorkoutAndSkipsPlannedAndWarmups() {
        val p = HistoryRepository.progress(history, "bench")
        assertThat(p.map { it.at }).containsExactly(1L, 2L).inOrder()
        assertThat(p[1].bestE1rm).isWithin(1e-6).of(105 * (1 + 3 / 30.0))
    }

    @Test fun progressPicksTheHighestEstimate() {
        val p = HistoryRepository.progress(history, "bench")
        // 100×5 → 116.7 beats 90×8 → 114
        assertThat(p[0].topWeightKg).isEqualTo(100.0)
        assertThat(p[0].topReps).isEqualTo(5)
    }

    @Test fun recordsKeepEachKindOfBest() {
        val r = HistoryRepository.records(history).associateBy { it.exerciseId }
        val bench = r.getValue("bench")
        assertThat(bench.heaviest.weightKg).isEqualTo(105.0)
        assertThat(bench.mostReps.reps).isEqualTo(8)
        assertThat(bench.bestE1rm).isWithin(1e-6).of(100 * (1 + 5 / 30.0))
        assertThat(r.keys).containsExactly("bench", "squat")
        assertThat(HistoryRepository.records(history).first().exerciseId).isAnyOf("bench", "squat")
    }
}
