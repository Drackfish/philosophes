package fr.philosophes.philosopher.fork.token;

import fr.philosophes.common.LamportClock;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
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

    @RepeatedTest(10)
    void neighbourPairsNeverShareAForkAndEveryoneEats() throws Exception {
        runDinner(defaultPairs(), 0, false);
    }

    @RepeatedTest(10)
    void anyPairsNeverShareAForkAndEveryoneEats() throws Exception {
        // sans contrainte de voisinage ; F0 très demandée
        int[][] pairs = {{0, 3}, {0, 1}, {2, 0}, {3, 4}, {0, 4}};
        runDinner(pairs, 0, false);
    }

    @Test
    void lostRequestsAreResent() throws Exception {
        InMemoryNetwork network = runDinner(defaultPairs(), 0.3, false);
        assertThat(network.lostRequests.get()).isPositive(); // des pertes ont bien eu lieu
    }

    @RepeatedTest(5)
    void duplicatedTokensAreIgnored() throws Exception {
        runDinner(defaultPairs(), 0, true);
    }

    private static int[][] defaultPairs() {
        int[][] pairs = new int[N][];
        for (int i = 0; i < N; i++) {
            pairs[i] = new int[]{i, (i + 1) % N};
        }
        return pairs;
    }

    private static InMemoryNetwork runDinner(int[][] pairs, double requestLossRate, boolean duplicateTokens)
            throws Exception {
        try (InMemoryNetwork network = new InMemoryNetwork(N, requestLossRate, duplicateTokens)) {
            List<TokenNode> nodes = new ArrayList<>();
            for (int i = 0; i < N; i++) {
                TokenNode node = new TokenNode(i, N, pairs[i], new LamportClock(), network.transport(i),
                        Duration.ofMillis(20)); // renvoi rapide : pertes rattrapées vite
                network.register(i, node);
                nodes.add(node);
            }

            AtomicIntegerArray users = new AtomicIntegerArray(N); // qui mange avec chaque fourchette
            for (int f = 0; f < N; f++) {
                users.set(f, FREE);
            }
            AtomicReference<String> violation = new AtomicReference<>();
            int[] meals = new int[N];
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
                            meals[id]++;
                            node.release();
                        }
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
            boolean blocked = threads.stream().anyMatch(Thread::isAlive);
            threads.forEach(Thread::interrupt);

            assertThat(violation.get()).as("safety").isNull();
            assertThat(blocked).as("deadlock or starvation: someone did not finish").isFalse();
            for (int i = 0; i < N; i++) {
                assertThat(meals[i]).as("meals of P" + i).isEqualTo(MEALS);
            }
            return network;
        }
    }
}
