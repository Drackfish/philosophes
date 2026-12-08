package fr.philosophes.philosopher.fork.zookeeper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.atomic.AtomicReference;

// N philosophes réels (une session Curator chacun) affamés en même temps, MEALS repas chacun
// même scénario que TokenProtocolConcurrencyTest (3.3) pour comparer : repas de 0 à 2 ms, pas de réflexion
final class ZooKeeperDinner {

    static final int FREE = -1;

    record Result(String violation, boolean blocked, int[] meals, Map<String, Integer> pairsChosen, long elapsedMs) {
    }

    private ZooKeeperDinner() {
    }

    // duringDinner : exécuté par le thread du test pendant le dîner (panne injectée), peut être null
    static Result run(List<ZooKeeperForkStrategy> philosophers, int mealsEach, ThrowingRunnable duringDinner)
            throws Exception {
        int n = philosophers.size();
        AtomicIntegerArray users = new AtomicIntegerArray(n); // qui mange avec chaque fourchette
        for (int f = 0; f < n; f++) {
            users.set(f, FREE);
        }
        AtomicReference<String> violation = new AtomicReference<>();
        int[] meals = new int[n];
        Map<String, Integer> pairsChosen = new ConcurrentHashMap<>();
        CountDownLatch ready = new CountDownLatch(n);
        CountDownLatch start = new CountDownLatch(1);
        List<Thread> threads = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            int id = i;
            ZooKeeperForkStrategy p = philosophers.get(i);
            Thread t = new Thread(() -> {
                try {
                    ready.countDown();
                    start.await();
                    for (int k = 0; k < mealsEach; k++) {
                        p.acquire();
                        int[] pair = p.heldPair(); // paire choisie dynamiquement à cette demande
                        pairsChosen.merge(Arrays.toString(pair), 1, (a, b) -> a + b);
                        for (int f : pair) {
                            // CAS : échoue si un autre mange déjà avec f
                            if (!users.compareAndSet(f, FREE, id)) {
                                violation.compareAndSet(null, "F" + f + " used by P" + id + " and P" + users.get(f));
                            }
                        }
                        Thread.sleep(ThreadLocalRandom.current().nextInt(0, 3)); // mange
                        for (int f : pair) {
                            users.compareAndSet(f, id, FREE);
                        }
                        meals[id]++;
                        p.release();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }, "zk-philosopher-" + i);
            threads.add(t);
            t.start();
        }

        ready.await(10, TimeUnit.SECONDS);
        long begin = System.nanoTime();
        start.countDown();
        if (duringDinner != null) {
            duringDinner.run();
        }
        for (Thread t : threads) {
            t.join(TimeUnit.SECONDS.toMillis(60));
        }
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - begin);
        boolean blocked = threads.stream().anyMatch(t -> t.isAlive());
        threads.forEach(t -> t.interrupt());
        return new Result(violation.get(), blocked, meals, pairsChosen, elapsedMs);
    }

    @FunctionalInterface
    interface ThrowingRunnable {
        void run() throws Exception;
    }
}
