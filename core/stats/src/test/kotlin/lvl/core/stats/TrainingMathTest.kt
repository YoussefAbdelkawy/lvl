package lvl.core.stats

import com.google.common.truth.Truth.assertThat
import lvl.core.model.Equipment
import lvl.core.model.Exercise
import lvl.core.model.Muscle
import lvl.core.model.StatFeed
import lvl.core.model.Tracking
import lvl.core.model.WeightUnit
import org.junit.Test

class TrainingMathTest {
    @Test fun e1rmIsEpley() {
        assertThat(e1rm(100.0, 1)).isEqualTo(100.0)
        assertThat(e1rm(100.0, 10)).isWithin(1e-9).of(133.333333333)
        assertThat(e1rm(0.0, 5)).isEqualTo(0.0)
        assertThat(e1rm(100.0, 0)).isEqualTo(0.0)
    }

    @Test fun prNeedsAnEarlierBestAndMustBeatIt() {
        assertThat(isPr(100.0, 5, null)).isFalse()
        assertThat(isPr(100.0, 5, e1rm(100.0, 5))).isFalse()
        assertThat(isPr(100.0, 6, e1rm(100.0, 5))).isTrue()
        assertThat(isPr(90.0, 10, e1rm(100.0, 5))).isTrue() // 120 > 116.7
    }

    @Test fun platesPerSideKg() {
        val l = Plates.perSide(142.5, WeightUnit.KG)
        assertThat(l.perSide).containsExactly(25.0, 25.0, 10.0, 1.25).inOrder()
        assertThat(l.remainder).isEqualTo(0.0)
    }

    @Test fun platesPerSideLbAndUnloadable() {
        assertThat(Plates.perSide(225.0, WeightUnit.LB).perSide).containsExactly(45.0, 45.0)
        assertThat(Plates.perSide(20.0, WeightUnit.KG).perSide).isEmpty()
        assertThat(Plates.perSide(101.0, WeightUnit.KG).remainder).isWithin(1e-9).of(1.0)
    }

    @Test fun heavyCompoundWarmupRamps() {
        val w = Warmups.generate(100.0, compound = true, barKg = 20.0, stepKg = 2.5)
        assertThat(w).containsExactly(
            WarmupSet(20.0, 10), WarmupSet(40.0, 5), WarmupSet(60.0, 3), WarmupSet(80.0, 1),
        ).inOrder()
    }

    @Test fun lightLiftsGetFewOrNoWarmups() {
        assertThat(Warmups.generate(8.0, compound = false, barKg = null, stepKg = 1.0)).isEmpty()
        assertThat(Warmups.generate(20.0, compound = false, barKg = null, stepKg = 1.0)).containsExactly(WarmupSet(10.0, 10))
        // Never as heavy as the work set, never under the bar.
        assertThat(Warmups.generate(22.5, compound = true, barKg = 20.0, stepKg = 2.5)).containsExactly(WarmupSet(20.0, 10))
        assertThat(Warmups.generate(20.0, compound = true, barKg = 20.0, stepKg = 2.5)).isEmpty()
    }

    @Test fun compoundIsReadOffTheName() {
        assertThat(Warmups.isCompound("Barbell Full Squat")).isTrue()
        assertThat(Warmups.isCompound("Lever Leg Extension")).isFalse()
        assertThat(Warmups.isCompound("Barbell Curl")).isFalse()
    }

    private fun ex(id: String, eq: Equipment, primary: List<Muscle>, secondary: List<Muscle> = emptyList(), tracking: Tracking = Tracking.WEIGHT_REPS) =
        Exercise(id, id, eq, primary, secondary, tracking, StatFeed.STRENGTH)

    @Test fun swapPrefersOtherEquipmentAndSameMuscle() {
        val bench = ex("bench", Equipment.BARBELL, listOf(Muscle.CHEST), listOf(Muscle.TRICEPS))
        val lib = listOf(
            bench,
            ex("incline bb", Equipment.BARBELL, listOf(Muscle.CHEST), listOf(Muscle.TRICEPS)),
            ex("db bench", Equipment.DUMBBELL, listOf(Muscle.CHEST), listOf(Muscle.TRICEPS)),
            ex("machine press", Equipment.MACHINE, listOf(Muscle.CHEST)),
            ex("push-up", Equipment.BODYWEIGHT, listOf(Muscle.CHEST), tracking = Tracking.REPS),
            ex("curl", Equipment.DUMBBELL, listOf(Muscle.BICEPS)),
            ex("cable fly", Equipment.CABLE, listOf(Muscle.CHEST)),
        )
        val alts = Swaps.alternatives(bench, lib).map { it.id }
        assertThat(alts).hasSize(3)
        assertThat(alts.first()).isEqualTo("db bench")
        assertThat(alts).containsNoneOf("bench", "push-up", "curl", "incline bb")
    }

    @Test fun swapConvertsWeightBetweenEquipment() {
        assertThat(Swaps.convert(100.0, Equipment.BARBELL, Equipment.DUMBBELL, 2.0)).isEqualTo(40.0)
        assertThat(Swaps.convert(40.0, Equipment.DUMBBELL, Equipment.BARBELL, 2.5)).isEqualTo(100.0)
        assertThat(Swaps.convert(100.0, Equipment.BARBELL, Equipment.BODYWEIGHT, 2.5)).isNull()
    }
}
