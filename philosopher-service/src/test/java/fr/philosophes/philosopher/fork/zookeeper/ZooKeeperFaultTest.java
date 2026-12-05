package fr.philosophes.philosopher.fork.zookeeper;

import org.apache.curator.framework.CuratorFramework;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

// pannes, en face de celles de la 3.3 (TokenProtocolConcurrencyTest) :
// - demandes perdues (3.3)        <-> serveur ZooKeeper arrêté puis relancé pendant le dîner
// - mort d'un philosophe (non couvert en 3.3 : jeton perdu) <-> session fermée : ses verrous éphémères disparaissent
// - interruption en attente       <-> ZooKeeperForkStrategyTest.interruptedWhileWaitingForTheSecondForkGivesTheFirstBack
// - jetons dupliqués : pas d'équivalent (ZooKeeper ordonne les écritures ; réponse perdue après création -> mode protégé de Curator)
class ZooKeeperFaultTest extends ZooKeeperTestSupport {

    @Test
    void dinnerSurvivesAZooKeeperRestart() throws Exception {
        List<ZooKeeperForkStrategy> philosophers = new ArrayList<>();
        for (int i = 0; i < N; i++) {
            philosophers.add(philosopher(i, PairRule.LEAST_REQUESTED));
        }

        ZooKeeperDinner.Result r = ZooKeeperDinner.run(philosophers, ZooKeeperConcurrencyTest.MEALS, () -> {
            Thread.sleep(200);  // en plein dîner
            server.restart();   // même port, mêmes données : les sessions (et donc les verrous) survivent
        });

        ZooKeeperConcurrencyTest.assertSafeAndLive(r); // Curator se reconnecte ; les erreurs sont réessayées
    }

    @Test
    void forksOfADeadPhilosopherAreFreedAutomatically() throws Exception {
        CuratorFramework doomed = newClient();
        ZooKeeperForkStrategy p0 = philosopher(doomed, 0, PairRule.NEIGHBOUR); // {0, 1}
        p0.acquire();
        ZooKeeperForkStrategy p1 = philosopher(1, PairRule.NEIGHBOUR); // {1, 2} : attend F1
        CompletableFuture<Void> p1Eats = CompletableFuture.runAsync(() -> {
            try {
                p1.acquire();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        });
        Thread.sleep(300);
        assertThat(p1Eats).isNotDone();

        doomed.close(); // P0 disparaît sans release() : sa session se termine, ses nœuds éphémères sont supprimés

        p1Eats.get(5, TimeUnit.SECONDS); // F1 libérée par ZooKeeper ; en 3.3, le jeton de P0 serait perdu
        assertThat(p1.heldPair()).containsExactly(1, 2);
    }
}
