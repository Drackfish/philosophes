package fr.philosophes.philosopher;

import java.time.Duration;

/**
 * Attente pendant une durée donnée. Abstraite pour que les tests de la boucle
 * n'attendent pas réellement (tests instantanés et déterministes).
 *
 * L'interruption n'est jamais avalée : elle remonte sous forme d'InterruptedException,
 * ce qui permet d'arrêter proprement la boucle.
 */
@FunctionalInterface
public interface Sleeper {

    void sleep(Duration duration) throws InterruptedException;

    /** Implémentation réelle. (Thread.sleep(Duration) n'existe qu'à partir de Java 19.) */
    static Sleeper real() {
        return duration -> Thread.sleep(duration.toMillis());
    }
}
