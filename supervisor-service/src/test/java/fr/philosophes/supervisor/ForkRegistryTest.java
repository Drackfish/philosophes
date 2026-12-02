package fr.philosophes.supervisor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ForkRegistryTest {

    private static final int FREE = ForkRegistry.FREE;

    private final ForkRegistry registry = new ForkRegistry(5, 0, false);

    // --- une fourchette (partie 2) ---

    @Test
    void allForksStartFree() {
        for (int i = 0; i < registry.count(); i++) {
            assertThat(registry.isFree(i)).isTrue();
            assertThat(registry.owner(i)).isEqualTo(FREE);
        }
    }

    @Test
    void acquireGivesTheForkToThePhilosopher() {
        assertThat(registry.acquire(2, 7)).isTrue();

        assertThat(registry.isFree(2)).isFalse();
        assertThat(registry.owner(2)).isEqualTo(7);
    }

    @Test
    void busyForkIsRefused() {
        registry.acquire(2, 7);

        assertThat(registry.acquire(2, 3)).isFalse();
        assertThat(registry.owner(2)).isEqualTo(7);
    }

    @Test
    void releasedForkCanBeTakenAgain() {
        registry.acquire(2, 7);
        registry.release(2);

        assertThat(registry.acquire(2, 3)).isTrue();
        assertThat(registry.owner(2)).isEqualTo(3);
    }

    @Test
    void existsOnlyForValidIds() {
        assertThat(registry.exists(0)).isTrue();
        assertThat(registry.exists(4)).isTrue();
        assertThat(registry.exists(5)).isFalse();
        assertThat(registry.exists(-1)).isFalse();
    }

    @Test
    void invalidConfigurationIsRejected() {
        assertThatThrownBy(() -> new ForkRegistry(1, 0, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("forks.count");
        assertThatThrownBy(() -> new ForkRegistry(5, -1, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("check-to-write-delay-ms");
    }

    @Test
    void singleForkOperationsBehaveTheSameWithLocking() {
        ForkRegistry locked = new ForkRegistry(5, 0, true);

        assertThat(locked.acquire(2, 7)).isTrue();
        assertThat(locked.acquire(2, 3)).isFalse();
        locked.release(2);
        assertThat(locked.owner(2)).isEqualTo(FREE);
    }

    // --- paire (partie 3) : chaque test tourne sans et avec verrou, la logique doit être identique ---

    @ParameterizedTest(name = "locking={0}")
    @ValueSource(booleans = {false, true})
    void pairIsForkIAndNext(boolean locking) {
        ForkRegistry r = new ForkRegistry(5, 0, locking);

        assertThat(r.acquirePair(1)).isTrue();

        assertThat(r.owner(1)).isEqualTo(1);
        assertThat(r.owner(2)).isEqualTo(1);
    }

    @ParameterizedTest(name = "locking={0}")
    @ValueSource(booleans = {false, true})
    void lastPhilosopherWrapsAroundToForkZero(boolean locking) {
        ForkRegistry r = new ForkRegistry(5, 0, locking);

        assertThat(r.acquirePair(4)).isTrue();

        assertThat(r.owner(4)).isEqualTo(4);
        assertThat(r.owner(0)).isEqualTo(4); // (4 + 1) mod 5
    }

    @ParameterizedTest(name = "locking={0}")
    @ValueSource(booleans = {false, true})
    void pairIsRefusedWithoutPartialReservationWhenLeftIsBusy(boolean locking) {
        ForkRegistry r = new ForkRegistry(5, 0, locking);
        r.acquire(1, 9);

        assertThat(r.acquirePair(1)).isFalse();

        assertThat(r.owner(1)).isEqualTo(9);
        assertThat(r.owner(2)).isEqualTo(FREE); // tout ou rien
    }

    @ParameterizedTest(name = "locking={0}")
    @ValueSource(booleans = {false, true})
    void pairIsRefusedWithoutPartialReservationWhenRightIsBusy(boolean locking) {
        ForkRegistry r = new ForkRegistry(5, 0, locking);
        r.acquire(2, 9);

        assertThat(r.acquirePair(1)).isFalse();

        assertThat(r.owner(1)).isEqualTo(FREE); // tout ou rien
        assertThat(r.owner(2)).isEqualTo(9);
    }

    @ParameterizedTest(name = "locking={0}")
    @ValueSource(booleans = {false, true})
    void neighboursShareAForkButNonNeighboursEatTogether(boolean locking) {
        ForkRegistry r = new ForkRegistry(5, 0, locking);

        assertThat(r.acquirePair(1)).isTrue();  // F1, F2
        assertThat(r.acquirePair(2)).isFalse(); // F2 prise par P1
        assertThat(r.acquirePair(3)).isTrue();  // F3, F4 : pas de conflit
    }

    @ParameterizedTest(name = "locking={0}")
    @ValueSource(booleans = {false, true})
    void releasePairFreesBothForks(boolean locking) {
        ForkRegistry r = new ForkRegistry(5, 0, locking);
        r.acquirePair(1);

        r.releasePair(1);

        assertThat(r.owner(1)).isEqualTo(FREE);
        assertThat(r.owner(2)).isEqualTo(FREE);
        assertThat(r.acquirePair(2)).isTrue(); // F2 de nouveau disponible
    }

    @ParameterizedTest(name = "locking={0}")
    @ValueSource(booleans = {false, true})
    void releasePairDoesNotFreeForksHeldByOthers(boolean locking) {
        ForkRegistry r = new ForkRegistry(5, 0, locking);
        r.acquirePair(1); // F1, F2

        r.releasePair(0); // P0 (F0, F1) ne tient rien

        assertThat(r.owner(1)).isEqualTo(1);
        assertThat(r.owner(2)).isEqualTo(1);
    }

    @Test
    void unknownPhilosopherIsRejected() {
        assertThatThrownBy(() -> registry.acquirePair(5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unknown philosopher");
        assertThatThrownBy(() -> registry.releasePair(-1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
