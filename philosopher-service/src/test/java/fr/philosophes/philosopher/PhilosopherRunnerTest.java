package fr.philosophes.philosopher;

import fr.philosophes.common.LamportClock;
import fr.philosophes.philosopher.fork.ForkStrategy;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/** Démarrage et arrêt du thread dédié, avec une vraie attente (Thread.sleep). */
class PhilosopherRunnerTest {

    @Test
    void stopInterruptsAndWaitsForTheThread() throws InterruptedException {
        // réflexion de 10 s : le thread sera forcément en train de dormir au moment du stop
        PhilosopherProperties props = new PhilosopherProperties(1, "http://monitor",
                Duration.ofSeconds(10), Duration.ofSeconds(10),
                Duration.ofSeconds(10), Duration.ofSeconds(10),
                Duration.ofMillis(500), Duration.ofMillis(500));
        MonitorClient monitor = mock(MonitorClient.class);
        PhilosopherLoop loop = new PhilosopherLoop(props, mock(ForkStrategy.class), monitor,
                new LamportClock(), Sleeper.real());
        PhilosopherRunner runner = new PhilosopherRunner(loop, props);

        runner.start();
        verify(monitor, timeout(2_000)).send(any()); // THINKING émis : le thread tourne
        assertThat(runner.isRunning()).isTrue();

        long start = System.nanoTime();
        runner.stop();
        long elapsedMs = Duration.ofNanos(System.nanoTime() - start).toMillis();

        // stop() n'a rendu la main qu'une fois le thread terminé, et bien avant la fin des 10 s
        assertThat(runner.isRunning()).isFalse();
        assertThat(elapsedMs).isLessThan(2_000);
    }
}
