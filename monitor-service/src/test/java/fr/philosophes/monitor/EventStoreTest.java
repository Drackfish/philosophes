package fr.philosophes.monitor;

import fr.philosophes.common.Event;
import fr.philosophes.common.EventType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static fr.philosophes.common.EventType.*;
import static org.assertj.core.api.Assertions.assertThat;

class EventStoreTest {

    private final EventStore store = new EventStore();

    private static Event ev(int id, EventType type, long lamport) {
        return new Event(id, type, lamport, System.currentTimeMillis());
    }

    @Test
    void historyIsSortedByLamportThenPhilosopherId() {
        store.add(ev(2, HUNGRY, 3));
        store.add(ev(1, EATING, 3));
        store.add(ev(0, THINKING, 1));
        store.add(ev(1, HUNGRY, 2));

        assertThat(store.history())
                .extracting(e -> e.lamport(), e -> e.philosopherId())
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1L, 0),
                        org.assertj.core.groups.Tuple.tuple(2L, 1),
                        org.assertj.core.groups.Tuple.tuple(3L, 1),
                        org.assertj.core.groups.Tuple.tuple(3L, 2));
    }

    @Test
    void historyIsACopyNotALiveView() {
        store.add(ev(0, HUNGRY, 1));
        List<Event> snapshot = store.history();
        store.add(ev(0, EATING, 2));

        assertThat(snapshot).hasSize(1);
        assertThat(store.history()).hasSize(2);
    }

    @Test
    void recentHistoryReturnsTheLastNInLamportOrder() {
        for (long l = 1; l <= 10; l++) {
            store.add(ev(0, HUNGRY, l));
        }
        assertThat(store.recentHistory(3)).extracting(e -> e.lamport()).containsExactly(8L, 9L, 10L);
        assertThat(store.recentHistory(100)).hasSize(10);
    }

    @Test
    void currentStateIsTheEventWithTheHighestLamport() {
        store.add(ev(0, HUNGRY, 1));
        store.add(ev(0, EATING, 2));

        assertThat(store.currentStates())
                .containsExactly(new PhilosopherState(0, EATING, 2, 0));
    }

    @Test
    void outOfOrderArrivalDoesNotOverwriteANewerState() {
        // DONE(3) reçu avant EATING(2) -> reste DONE
        store.add(ev(0, HUNGRY, 1));
        store.add(ev(0, DONE, 3));
        store.add(ev(0, EATING, 2));

        assertThat(store.currentStates())
                .containsExactly(new PhilosopherState(0, DONE, 3, 1));
        // historique : tout, trié
        assertThat(store.history()).extracting(e -> e.type()).containsExactly(HUNGRY, EATING, DONE);
    }

    @Test
    void currentStatesAreSortedByIdAndCountMeals() {
        store.add(ev(1, DONE, 4));
        store.add(ev(0, DONE, 3));
        store.add(ev(1, DONE, 7));

        assertThat(store.currentStates()).containsExactly(
                new PhilosopherState(0, DONE, 3, 1),
                new PhilosopherState(1, DONE, 7, 2));
        assertThat(store.mealCount(42)).isZero();
    }

    // 8 écrivains + 1 lecteur en parallèle : aucune perte, pas de ConcurrentModificationException
    @Test
    void concurrentWritersLoseNothing() throws Exception {
        int writers = 8;
        int perWriter = 1000;
        ExecutorService pool = Executors.newFixedThreadPool(writers + 1);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        for (int w = 0; w < writers; w++) {
            int id = w;
            futures.add(pool.submit(() -> {
                start.await(); // CountDownLatch : départ simultané -> max de conflits
                for (int k = 1; k <= perWriter; k++) {
                    store.add(ev(id, k % 2 == 0 ? DONE : EATING, k));
                }
                return null;
            }));
        }
        futures.add(pool.submit(() -> {
            start.await();
            for (int r = 0; r < 200; r++) {
                store.history();
                store.currentStates();
            }
            return null;
        }));

        start.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS); // get() : relance l'exception d'un thread du pool
        }
        pool.shutdown();

        assertThat(store.history()).hasSize(writers * perWriter);
        assertThat(store.currentStates()).hasSize(writers).allSatisfy(s -> {
            assertThat(s.state()).isEqualTo(DONE);
            assertThat(s.lamport()).isEqualTo(perWriter);
            assertThat(s.meals()).isEqualTo(perWriter / 2);
        });
    }

    // 8 threads, même philosophe : merge atomique -> max Lamport à la fin
    @Test
    void concurrentUpdatesOfTheSamePhilosopherKeepTheMaxLamport() throws Exception {
        int threads = 8;
        int perThread = 1000;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        for (int t = 0; t < threads; t++) {
            int offset = t;
            futures.add(pool.submit(() -> {
                start.await();
                // Lamport t, t+8, t+16... : tous uniques
                for (int k = 0; k < perThread; k++) {
                    store.add(ev(0, HUNGRY, offset + (long) k * threads));
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        long maxLamport = (long) threads * perThread - 1;
        assertThat(store.currentStates()).containsExactly(new PhilosopherState(0, HUNGRY, maxLamport, 0));
    }
}
