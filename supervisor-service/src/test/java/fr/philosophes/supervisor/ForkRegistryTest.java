package fr.philosophes.supervisor;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ForkRegistryTest {

    private final ForkRegistry registry = new ForkRegistry(5, 0);

    @Test
    void allForksStartFree() {
        for (int i = 0; i < registry.count(); i++) {
            assertThat(registry.isFree(i)).isTrue();
            assertThat(registry.owner(i)).isEqualTo(ForkRegistry.FREE);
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
        assertThatThrownBy(() -> new ForkRegistry(1, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("forks.count");
        assertThatThrownBy(() -> new ForkRegistry(5, -1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("check-to-write-delay-ms");
    }
}
