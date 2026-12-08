package fr.philosophes.philosopher.fork;

import fr.philosophes.philosopher.Sleeper;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static fr.philosophes.philosopher.fork.InMemorySupervisor.FREE;
import static org.assertj.core.api.Assertions.assertThat;

// failles de la stratégie naïve (§2) : ces tests PASSENT quand le bug se produit ; vraies attentes (Sleeper.real)
class NaiveSupervisorFlawsTest {

    private static final int N = 5;
    private static final Duration RETRY = Duration.ofMillis(10);

    private static void stopAll(List<Thread> threads) throws InterruptedException {
        threads.forEach(t -> t.interrupt());
        for (Thread t : threads) {
            t.join(2_000);
        }
    }

    @Test
    void everyoneHoldingTheLeftForkDeadlocks() throws InterruptedException {
        InMemorySupervisor supervisor = new InMemorySupervisor(N);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger ate = new AtomicInteger();
        List<Thread> philosophers = new ArrayList<>();

        for (int i = 0; i < N; i++) {
            // pause entre les 2 fourchettes : chacun prend Fi avant que quiconque demande F(i+1)
            NaiveSupervisorForkStrategy p = new NaiveSupervisorForkStrategy(
                    supervisor, Sleeper.real(), i, N, RETRY, Duration.ofMillis(200));
            Thread t = new Thread(() -> {
                try {
                    start.await();
                    p.acquire();
                    ate.incrementAndGet();
                } catch (InterruptedException e) {
                    // arrêt du test
                }
            }, "P" + i);
            philosophers.add(t);
            t.start();
        }
        start.countDown();

        Thread.sleep(1_000); // 5x la pause : sans interblocage, tous auraient mangé

        // vivacité violée : personne n'avance, attente circulaire Fi tenue par Pi
        assertThat(ate.get()).isZero();
        assertThat(supervisor.owners()).containsExactly(0, 1, 2, 3, 4);

        stopAll(philosophers);
        assertThat(supervisor.owners()).containsOnly(FREE); // interruption : chacun rend Fi
    }

    @Test
    void slowerNeighbourStarvesWithoutAQueue() throws InterruptedException {
        InMemorySupervisor supervisor = new InMemorySupervisor(N);
        AtomicInteger p1Meals = new AtomicInteger();
        AtomicInteger p2Meals = new AtomicInteger();

        // P2 (F2, F3) : mange 20 ms, rend, redemande aussitôt
        NaiveSupervisorForkStrategy p2 = new NaiveSupervisorForkStrategy(
                supervisor, Sleeper.real(), 2, N, RETRY, Duration.ZERO);
        Thread t2 = new Thread(() -> {
            try {
                while (true) {
                    p2.acquire();
                    try {
                        Thread.sleep(20);
                    } finally {
                        p2.release();
                    }
                    p2Meals.incrementAndGet();
                }
            } catch (InterruptedException e) {
                // arrêt du test
            }
        }, "P2");

        // P1 (F1, F2) : réessaie toutes les 50 ms ; F2 libre seulement quelques µs entre 2 repas de P2
        NaiveSupervisorForkStrategy p1 = new NaiveSupervisorForkStrategy(
                supervisor, Sleeper.real(), 1, N, Duration.ofMillis(50), Duration.ZERO);
        Thread t1 = new Thread(() -> {
            try {
                while (true) {
                    p1.acquire();
                    p1Meals.incrementAndGet();
                    p1.release();
                }
            } catch (InterruptedException e) {
                // arrêt du test
            }
        }, "P1");

        t2.start();
        while (supervisor.owner(2) != 2) { // P2 tient F2 avant que P1 arrive
            Thread.sleep(1);
        }
        t1.start();
        Thread.sleep(1_000);
        stopAll(List.of(t1, t2));

        // équité violée : pas d'interblocage (P2 mange sans arrêt), mais aucune file ne retient que P1 attend
        assertThat(p2Meals.get()).isGreaterThanOrEqualTo(20);
        assertThat(p1Meals.get()).isLessThanOrEqualTo(1); // probabiliste : fenêtre de quelques µs toutes les 50 ms
    }
}
