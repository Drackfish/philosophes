package fr.philosophes.philosopher.fork.zookeeper;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LeastRequestedPairRuleTest {

    @Test
    void picksTheForkWithFewestParticipants() {
        assertThat(LeastRequestedPairRule.choose(1, new int[]{2, 0, 3, 1, 2})).containsExactly(1, 3);
    }

    @Test
    void allEqualGivesTheSmallestOtherFork() {
        assertThat(LeastRequestedPairRule.choose(2, new int[]{0, 0, 0, 0, 0})).containsExactly(0, 2);
        assertThat(LeastRequestedPairRule.choose(0, new int[]{1, 1, 1, 1, 1})).containsExactly(0, 1);
    }

    @Test
    void tieBetweenTwoCandidatesGoesToTheSmallestNumber() {
        // F1 et F4 à 1 participant ; F1 gagne
        assertThat(LeastRequestedPairRule.choose(3, new int[]{2, 1, 2, 0, 1})).containsExactly(1, 3);
    }

    @Test
    void ownForkIsNeverChosenAsTheSecondEvenIfLeastRequested() {
        assertThat(LeastRequestedPairRule.choose(2, new int[]{3, 4, 0, 1, 5})).containsExactly(2, 3);
    }

    @Test
    void pairIsSortedWhetherTheChosenForkIsBelowOrAbove() {
        assertThat(LeastRequestedPairRule.choose(4, new int[]{0, 1, 1, 1, 9})).containsExactly(0, 4); // k < i
        assertThat(LeastRequestedPairRule.choose(0, new int[]{9, 1, 1, 0, 1})).containsExactly(0, 3); // k > i
    }

    @Test
    void twoForksLeaveNoChoice() {
        assertThat(LeastRequestedPairRule.choose(1, new int[]{7, 0})).containsExactly(0, 1);
    }

    @Test
    void neighbourRuleIsTheDefaultPairOfPart33() {
        assertThat(LeastRequestedPairRule.neighbour(1, 5)).containsExactly(1, 2);
        assertThat(LeastRequestedPairRule.neighbour(4, 5)).containsExactly(0, 4);
    }

    @Test
    void invalidInputsAreRejected() {
        assertThatThrownBy(() -> LeastRequestedPairRule.choose(0, new int[]{0}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> LeastRequestedPairRule.choose(5, new int[5]))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> LeastRequestedPairRule.choose(0, new int[]{0, -1}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> LeastRequestedPairRule.neighbour(5, 5))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
