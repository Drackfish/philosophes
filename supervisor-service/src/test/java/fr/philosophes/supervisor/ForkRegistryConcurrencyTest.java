package fr.philosophes.supervisor;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

// 3.1 / 3.2 : N philosophes demandent leur paire en même temps ; Pi et P(i+1) partagent F(i+1)
// invariant de sûreté : une fourchette n'apparaît jamais dans deux paires accordées
class ForkRegistryConcurrencyTest {

    private static final int N = 5;

    // 3.1 : ce test PASSE quand la faille se produit (démonstration)
    @Test
    void withoutLockingAForkIsGrantedTwice() throws Exception {
        // 50 ms entre vérifier et réserver : tous les threads vérifient avant que l'un d'eux écrive
        ForkRegistry registry = new ForkRegistry(N, 50, false);

        List<Integer> granted = requestAllPairsAtOnce(registry);

        // sûreté violée : au moins une fourchette appartient à deux paires accordées
        assertThat(maxClaimsOnAFork(granted)).isGreaterThan(1);
    }

    // 3.2 : même scénario, même délai de course (plus court : avec le verrou les demandes passent une par une)
    @RepeatedTest(100)
    void withLockingNoForkIsEverGrantedTwice() throws Exception {
        ForkRegistry registry = new ForkRegistry(N, 2, true);

        List<Integer> granted = requestAllPairsAtOnce(registry);

        assertThat(maxClaimsOnAFork(granted)).isLessThanOrEqualTo(1); // sûreté
        assertThat(granted).isNotEmpty()                              // vivacité : le premier entré obtient sa paire
                .hasSizeLessThanOrEqualTo(N / 2);                     // conséquence : au plus 2 repas sur 5 places
        for (int p : granted) {                                       // l'état final reflète les réponses données
            assertThat(registry.owner(registry.leftFork(p))).isEqualTo(p);
            assertThat(registry.owner(registry.rightFork(p))).isEqualTo(p);
        }
    }

    // lance les N acquirePair avec un départ commun ; renvoie les philosophes à qui la paire a été accordée
    private static List<Integer> requestAllPairsAtOnce(ForkRegistry registry) throws Exception {
        CountDownLatch ready = new CountDownLatch(N); // tous les threads sont démarrés...
        CountDownLatch start = new CountDownLatch(1); // ...puis partent ensemble
        ExecutorService pool = Executors.newFixedThreadPool(N);
        try {
            List<Future<Boolean>> answers = new ArrayList<>();
            for (int p = 0; p < N; p++) {
                int philosopherId = p;
                answers.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return registry.acquirePair(philosopherId);
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<Integer> granted = new ArrayList<>();
            for (int p = 0; p < N; p++) {
                if (answers.get(p).get(5, TimeUnit.SECONDS)) { // get : relance une exception du thread
                    granted.add(p);
                }
            }
            return granted;
        } finally {
            pool.shutdownNow();
        }
    }

    // compte, pour chaque fourchette, le nombre de paires accordées qui la contiennent ; renvoie le max
    // calculé à partir des réponses, pas du tableau : sans verrou, le tableau ne garde que le dernier écrivain
    private static int maxClaimsOnAFork(List<Integer> granted) {
        int[] claims = new int[N];
        for (int p : granted) {
            claims[p]++;           // Fi
            claims[(p + 1) % N]++; // F(i+1) mod N
        }
        int max = 0;
        for (int c : claims) {
            max = Math.max(max, c);
        }
        return max;
    }
}
