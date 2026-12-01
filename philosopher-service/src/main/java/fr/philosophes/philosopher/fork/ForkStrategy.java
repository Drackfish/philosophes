package fr.philosophes.philosopher.fork;

/**
 * Manière d'obtenir et de rendre les deux fourchettes.
 * Une implémentation par partie du sujet, choisie par profil Spring
 * (spoiled, naive-supervisor, lock-supervisor, token, zookeeper).
 * La boucle du philosophe ne connaît que cette interface.
 */
public interface ForkStrategy {

    /**
     * Bloque jusqu'à ce que le philosophe tienne ses deux fourchettes.
     *
     * @throws InterruptedException si le thread est interrompu pendant l'attente
     *         (arrêt du service) : dans ce cas aucune fourchette n'est considérée acquise
     */
    void acquire() throws InterruptedException;

    /** Rend les deux fourchettes. Appelé uniquement après un {@link #acquire()} réussi. */
    void release();
}
