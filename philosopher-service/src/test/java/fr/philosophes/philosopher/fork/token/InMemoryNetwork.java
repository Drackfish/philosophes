package fr.philosophes.philosopher.fork.token;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

// faux réseau : livraison asynchrone (comme HTTP), pannes simulables
class InMemoryNetwork implements AutoCloseable {

    private final Map<Integer, TokenNode> nodes = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final int n;
    private final double requestLossRate; // part des DEMANDES perdues
    private final boolean duplicateTokens; // chaque JETON livré 2 fois (réponse perdue puis renvoi)
    private final int maxDelayMs; // délai aléatoire de livraison -> messages réordonnés
    final AtomicInteger lostRequests = new AtomicInteger();

    InMemoryNetwork(int n, double requestLossRate, boolean duplicateTokens, int maxDelayMs) {
        this.n = n;
        this.requestLossRate = requestLossRate;
        this.duplicateTokens = duplicateTokens;
        this.maxDelayMs = maxDelayMs;
    }

    void register(int id, TokenNode node) {
        nodes.put(id, node);
    }

    PeerTransport transport(int selfId) {
        return new PeerTransport() {
            @Override
            public void broadcast(RequestMessage request) {
                for (int to = 0; to < n; to++) {
                    if (to == selfId) {
                        continue;
                    }
                    if (ThreadLocalRandom.current().nextDouble() < requestLossRate) {
                        lostRequests.incrementAndGet();
                        continue;
                    }
                    int peer = to;
                    executor.execute(() -> {
                        delay();
                        deliver(peer, node -> node.onRequest(request));
                    });
                }
            }

            @Override
            public void sendToken(int to, TokenMessage token) {
                executor.execute(() -> {
                    delay();
                    deliver(to, node -> node.onToken(token));
                });
                if (duplicateTokens) {
                    executor.execute(() -> { // doublon en retard : le jeton a pu repartir entre-temps
                        sleepQuietly(ThreadLocalRandom.current().nextInt(1, 5));
                        deliver(to, node -> node.onToken(token));
                    });
                }
            }

            @Override
            public void close() {
            }
        };
    }

    // philosophe non enregistré = en panne : message perdu
    private void deliver(int to, Consumer<TokenNode> action) {
        TokenNode node = nodes.get(to);
        if (node != null) {
            action.accept(node);
        }
    }

    private void delay() {
        if (maxDelayMs > 0) {
            sleepQuietly(ThreadLocalRandom.current().nextInt(0, maxDelayMs + 1));
        }
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
