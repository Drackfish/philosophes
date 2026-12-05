package fr.philosophes.philosopher.fork.zookeeper;

import org.apache.curator.framework.recipes.locks.InterProcessMutex;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static fr.philosophes.philosopher.fork.zookeeper.ZooKeeperForkStrategy.FORKS_PATH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

class ZooKeeperForkStrategyTest extends ZooKeeperTestSupport {

    private Thread hungry;

    @AfterEach
    void stopHungry() {
        if (hungry != null) {
            hungry.interrupt();
        }
    }

    // un autre philosophe (autre session) qui tient une fourchette ; pris et rendu par le thread du test
    private InterProcessMutex rival(int fork) {
        return new InterProcessMutex(newClient(), FORKS_PATH + "/" + fork);
    }

    private boolean freeFor(InterProcessMutex lock) throws Exception {
        if (lock.acquire(200, TimeUnit.MILLISECONDS)) {
            lock.release();
            return true;
        }
        return false;
    }

    // acquire bloquant : dans un thread à part (InterProcessMutex : rendu par le même thread)
    private CompletableFuture<Void> acquireInBackground(ZooKeeperForkStrategy p) {
        CompletableFuture<Void> done = new CompletableFuture<>();
        hungry = new Thread(() -> {
            try {
                p.acquire();
                done.complete(null);
            } catch (InterruptedException e) {
                done.completeExceptionally(e);
            }
        });
        hungry.start();
        return done;
    }

    @Test
    void takesBothForksThenReleasesThem() throws Exception {
        ZooKeeperForkStrategy p1 = philosopher(1, PairRule.NEIGHBOUR);
        InterProcessMutex f1 = rival(1);
        InterProcessMutex f2 = rival(2);

        p1.acquire();

        assertThat(p1.heldPair()).containsExactly(1, 2);
        assertThat(freeFor(f1)).isFalse();
        assertThat(freeFor(f2)).isFalse();

        p1.release();

        assertThat(p1.heldPair()).isNull();
        assertThat(freeFor(f1)).isTrue();
        assertThat(freeFor(f2)).isTrue();
    }

    @Test
    void leastRequestedRuleAvoidsABusyFork() throws Exception {
        InterProcessMutex f1 = rival(1);
        f1.acquire(); // F1 : 1 participant ; F2, F3, F4 : 0

        ZooKeeperForkStrategy p0 = philosopher(0, PairRule.LEAST_REQUESTED);
        p0.acquire();

        assertThat(p0.heldPair()).containsExactly(0, 2); // la moins demandée, plus petit numéro à égalité
        p0.release();
        f1.release();
    }

    @Test
    void neighbourRuleIgnoresParticipantCounts() throws Exception {
        InterProcessMutex f1 = rival(1);
        f1.acquire();

        assertThat(philosopher(0, PairRule.NEIGHBOUR).choosePair()).containsExactly(0, 1);
        f1.release();
    }

    @Test
    void lowerForkIsTakenFirstAndHeldWhileWaitingForTheHigherOne() throws Exception {
        InterProcessMutex f4 = rival(4);
        f4.acquire();
        ZooKeeperForkStrategy p4 = philosopher(4, PairRule.NEIGHBOUR); // paire {0, 4}

        CompletableFuture<Void> done = acquireInBackground(p4);

        await().atMost(5, TimeUnit.SECONDS).until(() -> p4.isLockedHere(0)); // F0 d'abord
        assertThat(done).isNotDone();
        f4.release();
        done.get(5, TimeUnit.SECONDS);
        assertThat(p4.heldPair()).containsExactly(0, 4);
    }

    @Test
    void higherForkIsNotTakenWhileTheLowerOneIsBusy() throws Exception {
        InterProcessMutex f0 = rival(0);
        f0.acquire();
        ZooKeeperForkStrategy p4 = philosopher(4, PairRule.NEIGHBOUR); // paire {0, 4}

        acquireInBackground(p4);

        Thread.sleep(300);
        assertThat(p4.isLockedHere(4)).isFalse(); // ordre croissant : F4 jamais tenue en attendant F0
        assertThat(freeFor(rival(4))).isTrue();
        f0.release();
    }

    @Test
    void interruptedWhileWaitingForTheSecondForkGivesTheFirstBack() throws Exception {
        InterProcessMutex f2 = rival(2);
        f2.acquire();
        ZooKeeperForkStrategy p1 = philosopher(1, PairRule.NEIGHBOUR); // paire {1, 2}
        CompletableFuture<Void> done = acquireInBackground(p1);
        await().atMost(5, TimeUnit.SECONDS).until(() -> p1.isLockedHere(1));

        hungry.interrupt();

        assertThatThrownBy(() -> done.get(5, TimeUnit.SECONDS)).hasCauseInstanceOf(InterruptedException.class);
        assertThat(p1.isLockedHere(1)).isFalse();
        assertThat(freeFor(rival(1))).isTrue(); // F1 rendue : pas de fuite
        f2.release();
    }

    @Test
    void invalidConfigurationIsRejected() {
        assertThatThrownBy(() -> new ZooKeeperForkStrategy(newClient(), 5, N, PairRule.NEIGHBOUR, d -> { }, RETRY))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
