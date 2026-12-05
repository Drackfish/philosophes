package fr.philosophes.supervisor;

import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

// scénario commun aux tests 3.1 / 3.2 sur vrai Tomcat : 1 thread serveur par requête, comme en production
// même méthode que ForkRegistryConcurrencyTest, mais à travers HTTP
abstract class PairHttpConcurrencySupport {

    static final int N = 5; // forks.count par défaut

    @Value("${local.server.port}")
    private int port;

    private RestClient client() {
        return RestClient.create("http://localhost:" + port);
    }

    // exchange : renvoie le statut sans lever d'exception sur 409
    private int post(String action, int philosopherId) {
        return client().post()
                .uri("/pairs/{p}/{action}", philosopherId, action)
                .exchange((request, response) -> response.getStatusCode().value());
    }

    // contexte Spring partagé entre les tests : on remet toutes les fourchettes à zéro
    @AfterEach
    void releaseEverything() {
        for (int p = 0; p < N; p++) {
            post("release", p);
        }
    }

    // N POST /pairs/{p}/acquire avec départ commun ; renvoie les philosophes ayant reçu 200
    List<Integer> requestAllPairsAtOnce() throws Exception {
        CountDownLatch ready = new CountDownLatch(N);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(N);
        try {
            List<Future<Integer>> statuses = new ArrayList<>();
            for (int p = 0; p < N; p++) {
                int philosopherId = p;
                statuses.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return post("acquire", philosopherId);
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<Integer> granted = new ArrayList<>();
            for (int p = 0; p < N; p++) {
                int status = statuses.get(p).get(10, TimeUnit.SECONDS);
                assertThat(status).isIn(200, 409);
                if (status == 200) {
                    granted.add(p);
                }
            }
            return granted;
        } finally {
            pool.shutdownNow();
        }
    }

    // nombre max de paires accordées contenant une même fourchette (calculé sur les réponses, pas sur l'état)
    static int maxClaimsOnAFork(List<Integer> granted) {
        int[] claims = new int[N];
        for (int p : granted) {
            claims[p]++;
            claims[(p + 1) % N]++;
        }
        int max = 0;
        for (int c : claims) {
            max = Math.max(max, c);
        }
        return max;
    }
}
