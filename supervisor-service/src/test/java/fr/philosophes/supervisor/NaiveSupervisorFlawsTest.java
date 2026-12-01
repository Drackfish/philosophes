package fr.philosophes.supervisor;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

// failles du superviseur naïf (§2) : ces tests PASSENT quand le bug se produit ; inversés en 3.2
// vrai Tomcat (port aléatoire) : 1 thread par requête, comme en production
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "forks.check-to-write-delay-ms=300") // fenêtre de course élargie
class NaiveSupervisorFlawsTest {

    private static final int PHILOSOPHERS = 5;

    @Value("${local.server.port}")
    private int port;

    private RestClient client() {
        return RestClient.create("http://localhost:" + port);
    }

    // exchange : renvoie le statut sans lever d'exception sur 409
    private int acquire(int forkId, int philosopherId) {
        return client().post()
                .uri("/forks/{id}/acquire?philosopherId={p}", forkId, philosopherId)
                .exchange((request, response) -> response.getStatusCode().value());
    }

    @Test
    void sameForkIsGrantedToSeveralPhilosophers() throws Exception {
        CountDownLatch start = new CountDownLatch(1); // départ commun : maximise le chevauchement
        ExecutorService pool = Executors.newFixedThreadPool(PHILOSOPHERS);
        try {
            List<Future<Integer>> statuses = new ArrayList<>();
            for (int p = 0; p < PHILOSOPHERS; p++) {
                int philosopherId = p;
                statuses.add(pool.submit(() -> {
                    start.await();
                    return acquire(0, philosopherId);
                }));
            }
            start.countDown();

            int granted = 0;
            for (Future<Integer> status : statuses) {
                if (status.get(5, TimeUnit.SECONDS) == 200) { // get : relance une exception du thread
                    granted++;
                }
            }

            // sûreté violée : plusieurs 200 pour une seule fourchette
            assertThat(granted).isGreaterThan(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void releaseDoesNotCheckTheOwner() {
        assertThat(acquire(2, 1)).isEqualTo(200);

        // P3 libère la fourchette de P1 : l'API ne dit même pas qui libère
        client().post().uri("/forks/2/release").retrieve().toBodilessEntity();

        // P1 croit toujours la tenir, mais P3 l'obtient aussi
        assertThat(acquire(2, 3)).isEqualTo(200);
    }
}
