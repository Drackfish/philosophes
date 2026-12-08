package fr.philosophes.philosopher.fork.token;

import fr.philosophes.common.LamportClock;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

// N philosophes réels (TokenNode) sur un faux réseau, tous affamés en même temps
// sûreté : une fourchette jamais utilisée par 2 ; vivacité : tous finissent leurs repas (pas d'interblocage)
class TokenProtocolConcurrencyTest {

    private static final int N = 5;
    private static final int MEALS = 30;
    private static final int FREE = -1;
    private static final Duration RETRY = Duration.ofMillis(20); // renvoi rapide : pertes rattrapées vite

    @RepeatedTest(10)
    void neighbourPairsNeverShareAForkAndEveryoneEats() throws Exception {
        runDinner(defaultPairs(), 0, false, 0);
    }

    @RepeatedTest(10)
    void anyPairsNeverShareAForkAndEveryoneEats() throws Exception {
        // sans contrainte de voisinage ; F0 très demandée
        int[][] pairs = {{0, 3}, {0, 1}, {2, 0}, {3, 4}, {0, 4}};
        runDinner(pairs, 0, false, 0);
    }

    @Test
    void lostRequestsAreResent() throws Exception {
        InMemoryNetwork network = runDinner(defaultPairs(), 0.3, false, 0).network();
        assertThat(network.lostRequests.get()).isPositive(); // des pertes ont bien eu lieu
    }

    @RepeatedTest(5)
    void duplicatedTokensAreIgnored() throws Exception {
        runDinner(defaultPairs(), 0, true, 0);
    }

    @RepeatedTest(5)
    void delayedAndReorderedMessagesKeepSafetyAndLiveness() throws Exception {
        runDinner(defaultPairs(), 0, false, 5);
    }

    @RepeatedTest(5)
    void noPhilosopherIsLeftFarBehind() throws Exception {
        // équité : quand le 1er a fini, personne n'est quasi à l'arrêt
        // mesuré : P3 finit 1er, P0 et P4 à 8-14 / 30 (partage de F0 imposé par l'ordre croissant)
        // -> pas de famine, mais débit inégal : limite documentée (docs/partie4-analyse.md)
        int[] meals = runDinner(defaultPairs(), 0, false, 0).mealsWhenFirstDone();
        for (int i = 0; i < N; i++) {
            assertThat(meals[i]).as("meals when the first one finished: " + Arrays.toString(meals))
                    .isGreaterThanOrEqualTo(MEALS / 6);
        }
    }

    @Test
    void deadPhilosopherOnlyStarvesThoseWhoNeedItsFork() throws Exception {
        // P3 en panne définitive : F3 perdue avec lui (limite connue, cf. HttpPeerTransport)
        int n = 4;
        int[][] pairs = {{0, 1}, {0, 1}, {2, 3}};
        try (InMemoryNetwork network = new InMemoryNetwork(n, 0, false, 0)) {
            List<Thread> threads = new ArrayList<>();
            for (int i = 0; i < pairs.length; i++) {
                TokenNode node = new TokenNode(i, n, pairs[i], new LamportClock(), network.transport(i), RETRY);
                network.register(i, node);
                threads.add(new Thread(() -> {
                    try {
                        for (int k = 0; k < MEALS; k++) {
                            node.acquire();
                            node.release();
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }, "philosopher-" + i));
            }
            threads.forEach(t -> t.start());

            threads.get(0).join(TimeUnit.SECONDS.toMillis(30));
            threads.get(1).join(TimeUnit.SECONDS.toMillis(30));
            boolean p0Done = !threads.get(0).isAlive();
            boolean p1Done = !threads.get(1).isAlive();
            boolean p2Starving = threads.get(2).isAlive();
            threads.forEach(t -> t.interrupt());

            assertThat(p0Done).as("P0 does not need F3").isTrue();
            assertThat(p1Done).as("P1 does not need F3").isTrue();
            assertThat(p2Starving).as("P2 needs F3, lost with P3").isTrue();
        }
    }

    private record Dinner(InMemoryNetwork network, int[] mealsWhenFirstDone) {
    }

    private static int[][] defaultPairs() {
        int[][] pairs = new int[N][];
        for (int i = 0; i < N; i++) {
            pairs[i] = new int[]{i, (i + 1) % N};
        }
        return pairs;
    }

    private static Dinner runDinner(int[][] pairs, double requestLossRate, boolean duplicateTokens, int maxDelayMs)
            throws Exception {
        try (InMemoryNetwork network = new InMemoryNetwork(N, requestLossRate, duplicateTokens, maxDelayMs)) {
            List<TokenNode> nodes = new ArrayList<>();
            for (int i = 0; i < N; i++) {
                TokenNode node = new TokenNode(i, N, pairs[i], new LamportClock(), network.transport(i), RETRY);
                network.register(i, node);
                nodes.add(node);
            }

            AtomicIntegerArray users = new AtomicIntegerArray(N); // qui mange avec chaque fourchette
            for (int f = 0; f < N; f++) {
                users.set(f, FREE);
            }
            AtomicReference<String> violation = new AtomicReference<>();
            AtomicIntegerArray meals = new AtomicIntegerArray(N);
            AtomicReference<int[]> mealsWhenFirstDone = new AtomicReference<>();
            CountDownLatch start = new CountDownLatch(1);
            List<Thread> threads = new ArrayList<>();

            for (int i = 0; i < N; i++) {
                int id = i;
                TokenNode node = nodes.get(i);
                Thread t = new Thread(() -> {
                    try {
                        start.await();
                        for (int k = 0; k < MEALS; k++) {
                            node.acquire();
                            for (int f : node.pair()) {
                                // CAS : échoue si un autre mange déjà avec f
                                if (!users.compareAndSet(f, FREE, id)) {
                                    violation.compareAndSet(null, "F" + f + " used by P" + id + " and P" + users.get(f));
                                }
                            }
                            Thread.sleep(ThreadLocalRandom.current().nextInt(0, 3)); // mange
                            for (int f : node.pair()) {
                                users.compareAndSet(f, id, FREE);
                            }
                            meals.incrementAndGet(id);
                            node.release();
                        }
                        mealsWhenFirstDone.compareAndSet(null, snapshot(meals)); // seul le 1er fini réussit
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }, "philosopher-" + i);
                threads.add(t);
                t.start();
            }

            start.countDown();
            for (Thread t : threads) {
                t.join(TimeUnit.SECONDS.toMillis(30));
            }
            boolean blocked = threads.stream().anyMatch(t -> t.isAlive());
            threads.forEach(t -> t.interrupt());

            assertThat(violation.get()).as("safety").isNull();
            assertThat(blocked).as("deadlock or starvation: someone did not finish").isFalse();
            for (int i = 0; i < N; i++) {
                assertThat(meals.get(i)).as("meals of P" + i).isEqualTo(MEALS);
            }
            return new Dinner(network, mealsWhenFirstDone.get());
        }
    }

    private static int[] snapshot(AtomicIntegerArray meals) {
        int[] copy = new int[meals.length()];
        for (int i = 0; i < copy.length; i++) {
            copy[i] = meals.get(i);
        }
        return copy;
    }
}
