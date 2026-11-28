package lvl.feature.train

import com.google.common.truth.Truth.assertThat
import lvl.core.model.BodyGroup
import lvl.core.model.Equipment
import lvl.core.model.Exercise
import lvl.core.model.Muscle
import lvl.core.model.PlannedExercise
import lvl.core.model.PlannedSet
import lvl.core.model.RoutineDay
import lvl.core.model.SetType
import lvl.core.model.StatFeed
import lvl.core.model.Tracking
import lvl.core.model.WeightUnit
import lvl.feature.train.RoutineEdits.addSet
import lvl.feature.train.RoutineEdits.move
import lvl.feature.train.RoutineEdits.next
import lvl.feature.train.RoutineEdits.toggleSuperset
import org.junit.Test

class RoutineEditsTest {
    private fun pe(id: String, group: Int? = null) = PlannedExercise(id, listOf(PlannedSet(reps = 10)), group)
    private fun day(vararg e: PlannedExercise) = RoutineDay(name = "A", exercises = e.toList())

    @Test
    fun supersetLinksAndUnlinks() {
        val linked = day(pe("a"), pe("b"), pe("c")).toggleSuperset(1)
        assertThat(linked.exercises.map { it.supersetGroup }).containsExactly(1, 1, null).inOrder()
        val three = linked.toggleSuperset(2)
        assertThat(three.exercises.map { it.supersetGroup }).containsExactly(1, 1, 1).inOrder()
        val unlinked = linked.toggleSuperset(1)
        assertThat(unlinked.exercises.map { it.supersetGroup }).containsExactly(null, null, null).inOrder()
    }

    @Test
    fun firstExerciseCannotLinkUpwards() {
        val d = day(pe("a"), pe("b"))
        assertThat(d.toggleSuperset(0)).isEqualTo(d)
    }

    @Test
    fun secondSupersetGetsItsOwnGroup() {
        val d = day(pe("a"), pe("b"), pe("c"), pe("d")).toggleSuperset(1).toggleSuperset(3)
        assertThat(d.exercises.map { it.supersetGroup }).containsExactly(1, 1, 2, 2).inOrder()
    }

    @Test
    fun moveStaysInBounds() {
        assertThat(listOf(1, 2, 3).move(0, -1)).containsExactly(1, 2, 3).inOrder()
        assertThat(listOf(1, 2, 3).move(0, 1)).containsExactly(2, 1, 3).inOrder()
        assertThat(listOf(1, 2, 3).move(2, 1)).containsExactly(1, 2, 3).inOrder()
    }

    @Test
    fun addedSetCopiesTheLastOneAsWorking() {
        val p = PlannedExercise("a", listOf(PlannedSet(SetType.DROP, reps = 8, weightKg = 50.0))).addSet()
        assertThat(p.sets.last()).isEqualTo(PlannedSet(SetType.WORKING, reps = 8, weightKg = 50.0))
    }

    @Test
    fun setTypeCyclesThroughAll() {
        var t = SetType.WORKING
        val seen = mutableSetOf<SetType>()
        repeat(SetType.entries.size) { seen += t; t = t.next() }
        assertThat(seen).containsExactlyElementsIn(SetType.entries)
    }

    @Test
    fun summaryShowsWeightInTheChosenUnit() {
        val p = PlannedExercise("a", List(3) { PlannedSet(reps = 5, weightKg = 100.0) })
        assertThat(summary(p, Tracking.WEIGHT_REPS, WeightUnit.KG)).startsWith("3 × 5 reps @ 100 kg")
        assertThat(summary(p, Tracking.WEIGHT_REPS, WeightUnit.LB)).startsWith("3 × 5 reps @ 220.5 lb")
    }

    @Test
    fun libraryFilterMatchesAllWordsAndGroup() {
        fun ex(name: String, m: Muscle) = Exercise(name, name, Equipment.BARBELL, listOf(m), emptyList(), Tracking.WEIGHT_REPS, StatFeed.STRENGTH)
        val all = listOf(ex("Barbell Bench Press", Muscle.CHEST), ex("Dumbbell Bench Press", Muscle.CHEST), ex("Barbell Curl", Muscle.BICEPS))
        assertThat(ExerciseLibraryViewModel.filter(all, "bench barbell", null).map { it.name }).containsExactly("Barbell Bench Press")
        assertThat(ExerciseLibraryViewModel.filter(all, "", BodyGroup.ARMS).map { it.name }).containsExactly("Barbell Curl")
    }
}
