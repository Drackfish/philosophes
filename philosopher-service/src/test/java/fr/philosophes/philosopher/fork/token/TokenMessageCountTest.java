package fr.philosophes.philosopher.fork.token;

import fr.philosophes.common.LamportClock;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

// mesure pour la comparaison 3.3 / 3.4 (ajoutée en 3.4, sans toucher au code du profil token) :
// messages par repas, comptés par un décorateur autour du transport d'InMemoryNetwork
// même dîner que TokenProtocolConcurrencyTest (5 philosophes, 30 repas, paires voisines, sans perte)
class TokenMessageCountTest {

    private static final Logger log = LoggerFactory.getLogger(TokenMessageCountTest.class);
    private static final int N = 5;
    private static final int MEALS = 30;

    private final AtomicLong requests = new AtomicLong(); // 1 diffusion = N-1 messages
    private final AtomicLong tokens = new AtomicLong();

    @Test
    void neighbourPairsMessagesPerMeal() throws Exception {
        long start = System.nanoTime();
        try (InMemoryNetwork network = new InMemoryNetwork(N, 0, false, 0)) {
            List<TokenNode> nodes = new ArrayList<>();
            for (int i = 0; i < N; i++) {
                TokenNode node = new TokenNode(i, N, new int[]{i, (i + 1) % N}, new LamportClock(),
                        counting(network.transport(i)), Duration.ofMillis(20));
                network.register(i, node);
                nodes.add(node);
            }
            dine(nodes);
        }
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

        long total = requests.get() + tokens.get();
        log.info("[mesure 3.3] {} messages ({} requests + {} tokens) for {} meals = {} per meal, {} ms",
                total, requests.get(), tokens.get(), N * MEALS, String.format("%.1f", (double) total / (N * MEALS)),
                elapsedMs);
        assertThat(tokens.get()).isPositive();
    }

    private PeerTransport counting(PeerTransport inner) {
        return new PeerTransport() {
            @Override
            public void broadcast(RequestMessage request) {
                requests.addAndGet(N - 1); // renvois compris
                inner.broadcast(request);
            }

            @Override
            public void sendToken(int to, TokenMessage token) {
                tokens.incrementAndGet();
                inner.sendToken(to, token);
            }

            @Override
            public void close() {
                inner.close();
            }
        };
    }

    private static void dine(List<TokenNode> nodes) throws InterruptedException {
        CountDownLatch start = new CountDownLatch(1);
        List<Thread> threads = new ArrayList<>();
        for (TokenNode node : nodes) {
            Thread t = new Thread(() -> {
                try {
                    start.await();
                    for (int k = 0; k < MEALS; k++) {
                        node.acquire();
                        Thread.sleep(ThreadLocalRandom.current().nextInt(0, 3)); // mange
                        node.release();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            threads.add(t);
            t.start();
        }
        start.countDown();
        for (Thread t : threads) {
            t.join(TimeUnit.SECONDS.toMillis(30));
        }
        assertThat(threads).noneMatch(t -> t.isAlive());
    }
}
