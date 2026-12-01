package fr.philosophes.supervisor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;

// naïf, volontaire (partie 2) : tableau simple, aucune synchro ; atomicité en 3.1/3.2
@Component
public class ForkRegistry {

    static final int FREE = -1;

    private final int[] owners; // id du propriétaire par fourchette, FREE si libre
    private final long checkToWriteDelayMs;

    public ForkRegistry(@Value("${forks.count:5}") int count,
                        @Value("${forks.check-to-write-delay-ms:0}") long checkToWriteDelayMs) {
        if (count < 2) {
            throw new IllegalArgumentException("forks.count must be >= 2, got " + count);
        }
        if (checkToWriteDelayMs < 0) {
            throw new IllegalArgumentException("forks.check-to-write-delay-ms must be >= 0, got " + checkToWriteDelayMs);
        }
        owners = new int[count];
        Arrays.fill(owners, FREE);
        this.checkToWriteDelayMs = checkToWriteDelayMs;
    }

    public int count() {
        return owners.length;
    }

    public boolean exists(int forkId) {
        return forkId >= 0 && forkId < owners.length;
    }

    public boolean isFree(int forkId) {
        return owners[forkId] == FREE;
    }

    public int owner(int forkId) {
        return owners[forkId];
    }

    public boolean acquire(int forkId, int philosopherId) {
        if (owners[forkId] != FREE) {
            return false;
        }
        // lecture puis écriture séparées : 2 threads peuvent passer le if ensemble (course voulue)
        pauseBetweenCheckAndWrite();
        owners[forkId] = philosopherId;
        return true;
    }

    // naïf : ne vérifie pas qui libère
    public void release(int forkId) {
        owners[forkId] = FREE;
    }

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
