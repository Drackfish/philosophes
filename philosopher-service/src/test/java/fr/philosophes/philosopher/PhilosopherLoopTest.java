package fr.philosophes.philosopher;

import fr.philosophes.common.Event;
import fr.philosophes.common.LamportClock;
import fr.philosophes.philosopher.fork.ForkStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static fr.philosophes.common.EventType.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

/** Tests unitaires de la boucle : client HTTP et fourchettes mockés, aucune vraie attente. */
class PhilosopherLoopTest {

    private static final int ID = 3;

    private final PhilosopherProperties props = new PhilosopherProperties(ID, "http://monitor",
            Duration.ofMillis(100), Duration.ofMillis(200),   // réflexion
            Duration.ofMillis(300), Duration.ofMillis(400),   // repas
            Duration.ofMillis(500), Duration.ofMillis(500));

    private ForkStrategy forks;
    private MonitorClient monitor;
    private final List<Duration> sleeps = new ArrayList<>();

    @BeforeEach
    void setUp() {
        forks = mock(ForkStrategy.class);
        monitor = mock(MonitorClient.class);
    }

    /** Boucle dont le Sleeper n'attend pas : il note seulement les durées demandées. */
    private PhilosopherLoop loop() {
        return loop(d -> sleeps.add(d));
    }

    private PhilosopherLoop loop(Sleeper sleeper) {
        return new PhilosopherLoop(props, forks, monitor, new LamportClock(), sleeper);
    }

    private List<Event> sentEvents() {
        ArgumentCaptor<Event> captor = ArgumentCaptor.forClass(Event.class);
        verify(monitor, atLeastOnce()).send(captor.capture());
        return captor.getAllValues();
    }

    @Test
    void eventsFollowTheLifecycleOrder() throws InterruptedException {
        PhilosopherLoop loop = loop();

        loop.begin();
        loop.cycle();
        loop.cycle();

        assertThat(sentEvents()).extracting(e -> e.type()).containsExactly(
                THINKING,
                HUNGRY, EATING, DONE,
                HUNGRY, EATING, DONE);
    }

    @Test
    void lamportClockIsStrictlyIncreasing() throws InterruptedException {
        PhilosopherLoop loop = loop();

        loop.begin();
        for (int i = 0; i < 5; i++) {
            loop.cycle();
        }

        List<Long> stamps = sentEvents().stream().map(e -> e.lamport()).toList();
        assertThat(stamps).hasSize(16).isSorted().doesNotHaveDuplicates();
        assertThat(stamps.get(0)).isEqualTo(1); // première transition = premier tick
    }

    @Test
    void everyEventCarriesThePhilosopherId() throws InterruptedException {
        PhilosopherLoop loop = loop();

        loop.begin();
        loop.cycle();

        assertThat(sentEvents()).extracting(e -> e.philosopherId()).containsOnly(ID);
    }

    @Test
    void forksAreAcquiredBeforeEatingAndReleasedBeforeDone() throws InterruptedException {
        PhilosopherLoop loop = loop();

        loop.cycle();

        InOrder order = inOrder(monitor, forks);
        order.verify(monitor).send(argThat(e -> e.type() == HUNGRY));
        order.verify(forks).acquire();
        order.verify(monitor).send(argThat(e -> e.type() == EATING));
        order.verify(forks).release();
        order.verify(monitor).send(argThat(e -> e.type() == DONE));
    }

    @Test
    void sleepDurationsStayWithinConfiguredRanges() throws InterruptedException {
        PhilosopherLoop loop = loop();

        loop.begin();             // pense
        for (int i = 0; i < 20; i++) {
            loop.cycle();         // mange, puis pense
        }

        // ordre des attentes : penser, puis (manger, penser) à chaque cycle
        for (int i = 0; i < sleeps.size(); i++) {
            Duration d = sleeps.get(i);
            if (i % 2 == 0) {
                assertThat(d).isBetween(props.thinkMin(), props.thinkMax());
            } else {
                assertThat(d).isBetween(props.eatMin(), props.eatMax());
            }
        }
    }

    @Test
    void interruptionWhileEatingStillReleasesForks() throws InterruptedException {
        // 1re attente (penser) normale, 2e attente (manger) interrompue
        Sleeper sleeper = mock(Sleeper.class);
        doNothing().doThrow(new InterruptedException()).when(sleeper).sleep(any());
        PhilosopherLoop loop = loop(sleeper);

        assertThatThrownBy(() -> loop.run()).isInstanceOf(InterruptedException.class);

        verify(forks).acquire();
        verify(forks).release();
        // repas interrompu : pas de DONE
        assertThat(sentEvents()).extracting(e -> e.type()).containsExactly(THINKING, HUNGRY, EATING);
    }

    @Test
    void interruptionWhileAcquiringDoesNotRelease() throws InterruptedException {
        doThrow(new InterruptedException()).when(forks).acquire();
        PhilosopherLoop loop = loop();

        assertThatThrownBy(() -> loop.cycle()).isInstanceOf(InterruptedException.class);

        verify(forks, never()).release(); // rien n'a été acquis, rien à rendre
        assertThat(sentEvents()).extracting(e -> e.type()).containsExactly(HUNGRY);
    }

    @Test
    void runStopsWhenThreadIsAlreadyInterrupted() {
        PhilosopherLoop loop = loop();
        Thread.currentThread().interrupt();
        try {
            assertThatThrownBy(() -> loop.run()).isInstanceOf(InterruptedException.class);
            assertThat(sentEvents()).extracting(e -> e.type()).containsExactly(THINKING);
        } finally {
            Thread.interrupted(); // nettoie le drapeau pour ne pas polluer les autres tests
        }
    }

    @Test
    void wallClockIsTheCurrentTime() throws InterruptedException {
        long before = System.currentTimeMillis();
        loop().begin();
        long after = System.currentTimeMillis();

        assertThat(sentEvents().get(0).wallClock()).isBetween(before, after);
    }
}
