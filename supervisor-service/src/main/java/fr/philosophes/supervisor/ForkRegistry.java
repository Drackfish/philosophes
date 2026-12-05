package fr.philosophes.supervisor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.function.BooleanSupplier;

// état des fourchettes du superviseur
// forks.locking=false : naïf (partie 2, 3.1) ; true : sections critiques verrouillées (3.2) ; même code dans les deux cas
@Component
public class ForkRegistry {

    static final int FREE = -1;

    private final int[] owners; // id du propriétaire par fourchette, FREE si libre
    private final long checkToWriteDelayMs;
    private final boolean locking;
    // verrou global : une paire touche 2 fourchettes ; 1 verrou par fourchette imposerait un ordre de prise
    // objet privé plutôt que this : aucun code extérieur ne peut le prendre
    private final Object lock = new Object();

    public ForkRegistry(@Value("${forks.count:5}") int count,
                        @Value("${forks.check-to-write-delay-ms:0}") long checkToWriteDelayMs,
                        @Value("${forks.locking:false}") boolean locking) {
        if (count < 2) {
            throw new IllegalArgumentException("forks.count must be >= 2, got " + count);
        }
        if (checkToWriteDelayMs < 0) {
            throw new IllegalArgumentException("forks.check-to-write-delay-ms must be >= 0, got " + checkToWriteDelayMs);
        }
        owners = new int[count];
        Arrays.fill(owners, FREE);
        this.checkToWriteDelayMs = checkToWriteDelayMs;
        this.locking = locking;
    }

    public int count() {
        return owners.length;
    }

    public boolean exists(int forkId) {
        return forkId >= 0 && forkId < owners.length;
    }

    // lectures hors verrou : affichage seulement (GET /forks/{id}), aucune décision prise dessus
    public boolean isFree(int forkId) {
        return owners[forkId] == FREE;
    }

    public int owner(int forkId) {
        return owners[forkId];
    }

    // --- une fourchette (partie 2) ---

    public boolean acquire(int forkId, int philosopherId) {
        return guard(() -> {
            if (owners[forkId] != FREE) {
                return false;
            }
            // lecture puis écriture séparées : sans verrou, 2 threads peuvent passer le if ensemble
            pauseBetweenCheckAndWrite();
            owners[forkId] = philosopherId;
            return true;
        });
    }

    // naïf : ne vérifie pas qui libère (faille de la partie 2, conservée)
    public void release(int forkId) {
        guardRun(() -> owners[forkId] = FREE);
    }

    // --- paire Fi, F(i+1) mod N (partie 3) ---

    // tout ou rien : les deux libres -> réservées ensemble, sinon refus sans rien réserver
    public boolean acquirePair(int philosopherId) {
        int left = leftFork(philosopherId);
        int right = rightFork(philosopherId);
        return guard(() -> {
            if (owners[left] != FREE || owners[right] != FREE) {
                return false;
            }
            pauseBetweenCheckAndWrite(); // section critique : vérifier les deux, puis réserver les deux
            owners[left] = philosopherId;
            owners[right] = philosopherId;
            return true;
        });
    }

    // ne libère que ce que ce philosophe tient vraiment (corrige la faille de release)
    public void releasePair(int philosopherId) {
        int left = leftFork(philosopherId);
        int right = rightFork(philosopherId);
        guardRun(() -> {
            releaseIfOwnedBy(left, philosopherId);
            releaseIfOwnedBy(right, philosopherId);
        });
    }

    // le superviseur calcule la paire lui-même : on ne fait pas confiance au client
    int leftFork(int philosopherId) {
        if (!exists(philosopherId)) {
            throw new IllegalArgumentException("unknown philosopher " + philosopherId);
        }
        return philosopherId;
    }

    int rightFork(int philosopherId) {
        return (leftFork(philosopherId) + 1) % owners.length;
    }

    private void releaseIfOwnedBy(int forkId, int philosopherId) {
        if (owners[forkId] == philosopherId) {
            owners[forkId] = FREE;
        }
    }

    // --- verrou ---

    // synchronized : libéré automatiquement (même sur exception) et rend les écritures visibles aux autres threads
    private boolean guard(BooleanSupplier criticalSection) {
        if (!locking) {
            return criticalSection.getAsBoolean();
        }
        synchronized (lock) {
            return criticalSection.getAsBoolean();
        }
    }

    // nom distinct de guard : évite une surcharge ambiguë entre lambdas
    private void guardRun(Runnable criticalSection) {
        guard(() -> {
            criticalSection.run();
            return true;
        });
    }

    // avec verrou, la pause se fait en le tenant : elle fait partie de la section critique
    private void pauseBetweenCheckAndWrite() {
        if (checkToWriteDelayMs == 0) {
            return;
        }
        try {
            Thread.sleep(checkToWriteDelayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // garde le drapeau pour Tomcat
        }
    }
}
