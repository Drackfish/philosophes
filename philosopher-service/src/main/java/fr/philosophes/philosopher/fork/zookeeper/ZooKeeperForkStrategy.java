package fr.philosophes.philosopher.fork.zookeeper;

import fr.philosophes.philosopher.Sleeper;
import fr.philosophes.philosopher.fork.ForkStrategy;
import org.apache.curator.framework.CuratorFramework;
import org.apache.curator.framework.recipes.locks.InterProcessMutex;
import org.apache.zookeeper.KeeperException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Arrays;

// partie 3.4 : un verrou distribué ZooKeeper (InterProcessMutex de Curator) par fourchette, sur /philosophes/forks/{k}
// sûreté : le verrou ZooKeeper ; interblocage : verrous pris dans l'ordre croissant (ordre total de Havender)
// équité : chaque InterProcessMutex sert ses demandeurs dans l'ordre d'arrivée (nœuds séquentiels -> FIFO)
public class ZooKeeperForkStrategy implements ForkStrategy {

    private static final Logger log = LoggerFactory.getLogger(ZooKeeperForkStrategy.class);
    static final String FORKS_PATH = "/philosophes/forks";

    private final int id;
    private final PairRule rule;
    private final InterProcessMutex[] locks; // index = numéro de fourchette
    private final Sleeper sleeper;
    private final Duration retry; // pause après une erreur ZooKeeper (connexion perdue...)

    // paire tenue ; écrite et lue par le seul thread de la boucle (InterProcessMutex l'impose aussi)
    private int[] held;

    public ZooKeeperForkStrategy(CuratorFramework client, int id, int forkCount, PairRule rule,
                                 Sleeper sleeper, Duration retry) {
        if (forkCount < 2 || id < 0 || id >= forkCount) {
            throw new IllegalArgumentException("expected 0 <= id < forkCount and forkCount >= 2, got id=" + id
                    + " forkCount=" + forkCount);
        }
        this.id = id;
        this.rule = rule;
        this.sleeper = sleeper;
        this.retry = retry;
        locks = new InterProcessMutex[forkCount];
        for (int k = 0; k < forkCount; k++) {
            locks[k] = new InterProcessMutex(client, FORKS_PATH + "/" + k);
        }
    }

    @Override
    public void acquire() throws InterruptedException {
        while (true) {
            try {
                int[] pair = choosePair(); // choix fait une fois, au moment de la demande
                lockInOrder(pair);
                held = pair;
                log.info("P{} holds F{} and F{} (rule {})", id, pair[0], pair[1], rule);
                return;
            } catch (InterruptedException e) {
                throw e; // contrat ForkStrategy : interrompu -> rien gardé (lockInOrder a rendu le 1er verrou)
            } catch (Exception e) {
                // ZooKeeper injoignable ou connexion perdue : rien n'est tenu, on recommence (nouveau choix de paire)
                log.warn("P{}: ZooKeeper error while acquiring, retry in {}: {}", id, retry, e.toString());
                sleeper.sleep(retry);
            }
        }
    }

    @Override
    public void release() {
        int[] pair = held;
        held = null;
        // ordre inverse de la prise ; une erreur n'empêche pas de rendre l'autre
        // (Curator supprime le nœud en « garanti » : réessaie en arrière-plan si la connexion est perdue)
        releaseQuietly(pair[1]);
        releaseQuietly(pair[0]);
    }

    int[] choosePair() throws Exception {
        if (rule == PairRule.NEIGHBOUR) {
            return LeastRequestedPairRule.neighbour(id, locks.length);
        }
        int[] participants = new int[locks.length];
        for (int k = 0; k < locks.length; k++) {
            if (k != id) {
                participants[k] = participantCount(k);
            }
        }
        int[] pair = LeastRequestedPairRule.choose(id, participants);
        log.debug("P{} participants {} -> F{} and F{}", id, Arrays.toString(participants), pair[0], pair[1]);
        return pair;
    }

    // détenteur + demandeurs en attente = enfants de /philosophes/forks/{k}
    private int participantCount(int fork) throws Exception {
        try {
            return locks[fork].getParticipantNodes().size();
        } catch (KeeperException.NoNodeException e) {
            return 0; // jamais demandée (ou nœud conteneur supprimé car vide) : personne
        }
    }

    // ordre croissant quelle que soit la paire : c'est ce qui exclut l'attente circulaire
    private void lockInOrder(int[] pair) throws Exception {
        InterProcessMutex first = locks[pair[0]];
        InterProcessMutex second = locks[pair[1]];
        first.acquire(); // bloque jusqu'à obtention ; interruption -> InterruptedException, nœud supprimé
        try {
            second.acquire();
        } catch (Exception e) {
            // échec ou interruption sur le second : on rend le premier, sinon il serait tenu à vie (fuite)
            releaseQuietly(pair[0]);
            throw e;
        }
    }

    private void releaseQuietly(int fork) {
        try {
            locks[fork].release();
        } catch (Exception e) {
            log.warn("P{}: F{} not released cleanly: {}", id, fork, e.toString());
        }
    }

    // observation (tests) : paire tenue, null sinon
    int[] heldPair() {
        return held == null ? null : held.clone();
    }

    boolean isLockedHere(int fork) {
        return locks[fork].isAcquiredInThisProcess();
    }
}
