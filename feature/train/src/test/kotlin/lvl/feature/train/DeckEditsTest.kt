package lvl.feature.train

import com.google.common.truth.Truth.assertThat
import lvl.core.stats.DescribedExercise
import lvl.core.stats.Prescription
import lvl.feature.train.DeckEdits.editSets
import lvl.feature.train.DeckEdits.remove
import lvl.feature.train.DeckEdits.swap
import org.junit.Test

class DeckEditsTest {
    private val deck = Deck(
        listOf(
            DescribedExercise("bench", "a", sure = false, alternatives = listOf("b", "c"), sets = Prescription(sets = 4, reps = listOf(8))),
            DescribedExercise("wobbles", null, sure = false, sets = Prescription(sets = 2)),
        ),
    )

    @Test fun swapKeepsTheSetsAndOffersTheOldExerciseBack() {
        val card = deck.swap(0, "b").cards[0]
        assertThat(card.exerciseId).isEqualTo("b")
        assertThat(card.sure).isTrue()
        assertThat(card.alternatives).containsExactly("a", "c").inOrder()
        assertThat(card.sets).isEqualTo(deck.cards[0].sets)
    }

    @Test fun swapFillsACardWithoutAnExercise() {
        val card = deck.swap(1, "z").cards[1]
        assertThat(card.exerciseId).isEqualTo("z")
        assertThat(card.sets.sets).isEqualTo(2)
    }

    @Test fun editsOnlyTouchTheirCard() {
        val next = deck.editSets(0) { it.copy(sets = 5) }
        assertThat(next.cards.map { it.sets.sets }).containsExactly(5, 2).inOrder()
        assertThat(deck.remove(0).cards.map { it.said }).containsExactly("wobbles")
    }
}
