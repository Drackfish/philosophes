package fr.philosophes.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

class LamportClockTest {

    @Test
    void startsAtZero() {
        assertEquals(0, new LamportClock().get());
    }

    @Test
    void tickIncrementsByOneAndReturnsNewValue() {
        LamportClock clock = new LamportClock();

        assertEquals(1, clock.tick());
        assertEquals(2, clock.tick());
        assertEquals(2, clock.get());
    }

    @Test
    void onReceiveWithGreaterTimestampJumpsToReceivedPlusOne() {
        LamportClock clock = new LamportClock();
        clock.tick(); // local = 1

        assertEquals(11, clock.onReceive(10));
        assertEquals(11, clock.get());
    }

    @Test
    void onReceiveWithSmallerTimestampIncrementsLocalValue() {
        LamportClock clock = new LamportClock();
        for (int i = 0; i < 5; i++) {
            clock.tick(); // local = 5
        }

        assertEquals(6, clock.onReceive(2));
    }

    @Test
    void onReceiveWithEqualTimestampIncrementsByOne() {
        LamportClock clock = new LamportClock();
        clock.tick();
        clock.tick(); // local = 2

        assertEquals(3, clock.onReceive(2));
    }

    /**
     * 10 threads font chacun 1000 tick() en même temps.
     * Si l'horloge n'était pas thread-safe, des incréments seraient perdus (valeur finale < 10 000)
     * ou deux threads recevraient la même valeur.
     */
    @Test
    void concurrentTicksLoseNoIncrementAndReturnDistinctValues() throws Exception {
        int threads = 10;
        int ticksPerThread = 1_000;
        LamportClock clock = new LamportClock();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1); // départ simultané de tous les threads

        try {
            List<Future<List<Long>>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                Callable<List<Long>> task = () -> {
                    start.await();
                    List<Long> seen = new ArrayList<>(ticksPerThread);
                    for (int i = 0; i < ticksPerThread; i++) {
                        seen.add(clock.tick());
                    }
                    return seen;
                };
                futures.add(pool.submit(task));
            }
            start.countDown();

            Set<Long> allValues = new HashSet<>();
            for (Future<List<Long>> f : futures) {
                allValues.addAll(f.get(10, TimeUnit.SECONDS));
            }

            assertEquals(threads * ticksPerThread, clock.get());
            assertEquals(threads * ticksPerThread, allValues.size(), "each tick() must return a unique value");
        } finally {
            pool.shutdownNow();
        }
    }

    /**
     * Mélange tick() et onReceive() en parallèle : l'horloge doit dépasser la plus grande
     * estampille reçue, et avoir avancé au moins une fois par opération.
     */
    @Test
    void concurrentTicksAndReceivesKeepClockConsistent() throws Exception {
        int threads = 10;
        int opsPerThread = 1_000;
        long maxReceived = 50_000;
        LamportClock clock = new LamportClock();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                boolean receiver = t % 2 == 0;
                futures.add(pool.submit(() -> {
                    start.await();
                    for (int i = 0; i < opsPerThread; i++) {
                        if (receiver) {
                            clock.onReceive(i * (maxReceived / opsPerThread));
                        } else {
                            clock.tick();
                        }
                    }
                    return null;
                }));
            }
            futures.add(pool.submit(() -> {
                start.await();
                clock.onReceive(maxReceived);
                return null;
            }));
            start.countDown();

            for (Future<?> f : futures) {
                f.get(10, TimeUnit.SECONDS);
            }

            long totalOps = (long) threads * opsPerThread + 1;
            assertTrue(clock.get() > maxReceived, "clock must exceed the largest received timestamp");
            assertTrue(clock.get() >= totalOps, "clock must advance at least once per operation");
        } finally {
            pool.shutdownNow();
        }
    }
}
