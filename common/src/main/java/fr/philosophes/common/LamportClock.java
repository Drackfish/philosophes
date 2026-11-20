package fr.philosophes.common;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Horloge logique de Lamport, thread-safe.
 *
 * <ul>
 *   <li>événement local : {@code clock = clock + 1} ({@link #tick()})</li>
 *   <li>réception d'un message estampillé {@code recu} : {@code clock = max(clock, recu) + 1}
 *       ({@link #onReceive(long)})</li>
 * </ul>
 *
 * Tout l'état tient dans une seule variable : un {@link AtomicLong} suffit, sans verrou.
 */
public final class LamportClock {

    private final AtomicLong counter = new AtomicLong(0);

    /** Événement local : incrémente l'horloge et renvoie la nouvelle valeur. */
    public long tick() {
        return counter.incrementAndGet();
    }

    /**
     * Réception d'un message portant l'estampille {@code received}.
     * {@code updateAndGet} rejoue le calcul (boucle CAS) si un autre thread a modifié
     * l'horloge entre la lecture et l'écriture : le "max + 1" est donc atomique.
     *
     * @return la nouvelle valeur de l'horloge
     */
    public long onReceive(long received) {
        return counter.updateAndGet(current -> Math.max(current, received) + 1);
    }

    /** Valeur courante, sans la modifier. */
    public long get() {
        return counter.get();
    }
}
