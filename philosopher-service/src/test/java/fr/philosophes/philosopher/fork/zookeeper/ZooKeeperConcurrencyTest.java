package fr.philosophes.philosopher.fork.zookeeper;

import org.junit.jupiter.api.RepeatedTest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// sûreté : une fourchette n'est jamais tenue par deux philosophes ; vivacité : tous finissent (pas d'interblocage)
class ZooKeeperConcurrencyTest extends ZooKeeperTestSupport {

    private static final Logger log = LoggerFactory.getLogger(ZooKeeperConcurrencyTest.class);
    static final int MEALS = 20;

    // paires choisies dynamiquement à chaque demande (la moins demandée) : n'importe quelles paires se croisent
    @RepeatedTest(3)
    void leastRequestedPairsNeverShareAForkAndEveryoneEats() throws Exception {
        ZooKeeperDinner.Result r = ZooKeeperDinner.run(philosophers(PairRule.LEAST_REQUESTED), MEALS, null);

        assertSafeAndLive(r);
        log.info("least-requested: pairs chosen {} in {} ms", r.pairsChosen(), r.elapsedMs());
    }

    // mêmes paires que la 3.3 par défaut
    @RepeatedTest(3)
    void neighbourPairsNeverShareAForkAndEveryoneEats() throws Exception {
        ZooKeeperDinner.Result r = ZooKeeperDinner.run(philosophers(PairRule.NEIGHBOUR), MEALS, null);

        assertSafeAndLive(r);
        assertThat(r.pairsChosen()).hasSize(N); // une paire fixe par philosophe
    }

    List<ZooKeeperForkStrategy> philosophers(PairRule rule) {
        List<ZooKeeperForkStrategy> list = new ArrayList<>();
        for (int i = 0; i < N; i++) {
            list.add(philosopher(i, rule)); // un client (une session) par philosophe
        }
        return list;
    }

    static void assertSafeAndLive(ZooKeeperDinner.Result r) {
        assertSafeAndLive(r, MEALS);
    }

    static void assertSafeAndLive(ZooKeeperDinner.Result r, int mealsEach) {
        assertThat(r.violation()).as("safety").isNull();
        assertThat(r.blocked()).as("deadlock or starvation: someone did not finish").isFalse();
        assertThat(r.meals()).as("meals").containsOnly(mealsEach);
    }
}
