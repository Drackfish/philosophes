package fr.philosophes.philosopher.fork;

import fr.philosophes.philosopher.Sleeper;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static fr.philosophes.philosopher.fork.InMemorySupervisor.FREE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NaiveSupervisorForkStrategyTest {

    private static final int FORKS = 5;
    private static final Duration RETRY = Duration.ofMillis(100);
    private static final Duration PAUSE = Duration.ZERO;

    private final InMemorySupervisor supervisor = new InMemorySupervisor(FORKS);
    private final List<Duration> sleeps = new ArrayList<>();

    private NaiveSupervisorForkStrategy strategy(int philosopherId, Sleeper sleeper) {
        return new NaiveSupervisorForkStrategy(supervisor, sleeper, philosopherId, FORKS, RETRY, PAUSE);
    }

    private NaiveSupervisorForkStrategy strategy(int philosopherId) {
        return strategy(philosopherId, d -> sleeps.add(d)); // n'attend pas, note les durées
    }

    @Test
    void philosopherTakesForkIAndNext() throws InterruptedException {
        strategy(1).acquire();

        assertThat(supervisor.owner(1)).isEqualTo(1);
        assertThat(supervisor.owner(2)).isEqualTo(1);
    }

    @Test
    void lastPhilosopherWrapsAroundToForkZero() throws InterruptedException {
        NaiveSupervisorForkStrategy p4 = strategy(4);

        p4.acquire();

        assertThat(p4.first()).isEqualTo(4);
        assertThat(p4.second()).isEqualTo(0); // (4 + 1) mod 5
        assertThat(supervisor.owner(4)).isEqualTo(4);
        assertThat(supervisor.owner(0)).isEqualTo(4);
    }

    @Test
    void releaseGivesBothForksBack() throws InterruptedException {
        NaiveSupervisorForkStrategy p1 = strategy(1);
        p1.acquire();

        p1.release();

        assertThat(supervisor.owners()).containsOnly(FREE);
    }

    @Test
    void busyForkIsRetriedUntilFree() throws InterruptedException {
        supervisor.acquire(2, 9); // voisin tient F2
        // 1re attente de retry : le voisin rend F2
        Sleeper neighbourReleases = d -> {
            sleeps.add(d);
            if (d.equals(RETRY)) {
                supervisor.release(2);
            }
        };

        strategy(1, neighbourReleases).acquire();

        assertThat(sleeps).contains(RETRY);
        assertThat(supervisor.owner(2)).isEqualTo(1);
    }

    @Test
    void interruptedWhileWaitingForSecondForkGivesFirstBack() {
        supervisor.acquire(2, 9); // F2 jamais libérée
        Sleeper interruptedOnRetry = d -> {
            if (d.equals(RETRY)) {
                throw new InterruptedException();
            }
        };

        assertThatThrownBy(() -> strategy(1, interruptedOnRetry).acquire())
                .isInstanceOf(InterruptedException.class);

        assertThat(supervisor.owner(1)).isEqualTo(FREE); // contrat : rien gardé
        assertThat(supervisor.owner(2)).isEqualTo(9);
    }

    @Test
    void philosopherIdMustMatchAFork() {
        assertThatThrownBy(() -> strategy(5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("fork-count");
    }
}
