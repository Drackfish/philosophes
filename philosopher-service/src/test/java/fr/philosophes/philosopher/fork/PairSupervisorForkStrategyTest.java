package fr.philosophes.philosopher.fork;

import fr.philosophes.philosopher.Sleeper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PairSupervisorForkStrategyTest {

    private static final int ID = 1;
    private static final Duration RETRY = Duration.ofMillis(100); // attentes dans [50, 150] ms

    @Mock
    private PairSupervisorClient supervisor;

    private final List<Duration> sleeps = new ArrayList<>();

    private PairSupervisorForkStrategy strategy(Sleeper sleeper) {
        return new PairSupervisorForkStrategy(supervisor, sleeper, ID, RETRY, new Random(42)); // graine fixe
    }

    private PairSupervisorForkStrategy strategy() {
        return strategy(d -> sleeps.add(d)); // n'attend pas, note les durées
    }

    @Test
    void grantedOnFirstTryDoesNotWait() throws InterruptedException {
        when(supervisor.acquirePair(ID)).thenReturn(true);
        PairSupervisorForkStrategy p = strategy();

        p.acquire();

        verify(supervisor, times(1)).acquirePair(ID);
        assertThat(sleeps).isEmpty();
        assertThat(p.lastRefusals()).isZero();
    }

    @Test
    void refusedThenRetriedAfterARandomDelay() throws InterruptedException {
        when(supervisor.acquirePair(ID)).thenReturn(false, false, true); // 2 refus puis accord
        PairSupervisorForkStrategy p = strategy();

        p.acquire();

        verify(supervisor, times(3)).acquirePair(ID);
        assertThat(sleeps).hasSize(2)
                .allSatisfy(d -> assertThat(d).isBetween(Duration.ofMillis(50), Duration.ofMillis(150)));
        assertThat(p.lastRefusals()).isEqualTo(2);
    }

    @Test
    void retryDelaysAreSpreadNotConstant() throws InterruptedException {
        Boolean[] refusals = new Boolean[199];
        Arrays.fill(refusals, false);
        when(supervisor.acquirePair(ID)).thenReturn(false, refusals).thenReturn(true); // 200 refus puis accord

        strategy().acquire();

        assertThat(sleeps).hasSize(200)
                .allSatisfy(d -> assertThat(d).isBetween(Duration.ofMillis(50), Duration.ofMillis(150)));
        assertThat(sleeps.stream().distinct().count()).isGreaterThan(1); // l'aléa désynchronise les voisins
    }

    @Test
    void refusalCountersTrackLastMealAndWorstCase() throws InterruptedException {
        when(supervisor.acquirePair(ID)).thenReturn(false, false, false, true) // repas 1 : 3 refus
                .thenReturn(true);                                             // repas 2 : 0 refus
        PairSupervisorForkStrategy p = strategy();

        p.acquire();
        p.release();
        p.acquire();

        assertThat(p.lastRefusals()).isZero();
        assertThat(p.maxRefusals()).isEqualTo(3);
    }

    @Test
    void releaseGivesThePairBack() {
        strategy().release();

        verify(supervisor).releasePair(ID);
    }

    @Test
    void interruptedWhileWaitingHoldsNothing() {
        when(supervisor.acquirePair(ID)).thenReturn(false);
        Sleeper interrupted = d -> {
            throw new InterruptedException();
        };

        assertThatThrownBy(() -> strategy(interrupted).acquire())
                .isInstanceOf(InterruptedException.class);

        verify(supervisor, never()).releasePair(ID); // tout ou rien : rien n'a été réservé, rien à rendre
    }
}
