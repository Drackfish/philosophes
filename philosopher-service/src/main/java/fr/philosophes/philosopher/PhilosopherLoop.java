package fr.philosophes.philosopher;

import fr.philosophes.common.Event;
import fr.philosophes.common.EventType;
import fr.philosophes.common.LamportClock;
import fr.philosophes.philosopher.fork.ForkStrategy;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Cycle de vie d'un philosophe, écrit une seule fois pour toutes les parties du sujet :
 *
 * <pre>
 * THINKING (une fois) → penser → [ HUNGRY → acquire → EATING → manger → release → DONE → penser ] en boucle
 * </pre>
 *
 * Seule la {@link ForkStrategy} change d'une partie à l'autre.
 */
@Component // bean : instancié par Spring, d'où aucun new PhilosopherLoop dans le code
public class PhilosopherLoop {

    private final PhilosopherProperties props;
    private final ForkStrategy forks;
    private final MonitorClient monitor;
    private final LamportClock clock;
    private final Sleeper sleeper;

    // injection par constructeur : Spring passe les beans (par type) ; tests : mocks/stubs
    public PhilosopherLoop(PhilosopherProperties props, ForkStrategy forks, MonitorClient monitor,
                           LamportClock clock, Sleeper sleeper) {
        this.props = props;
        this.forks = forks;
        this.monitor = monitor;
        this.clock = clock;
        this.sleeper = sleeper;
    }

    /** Boucle infinie ; ne se termine que par une interruption du thread. */
    public void run() throws InterruptedException {
        begin();
        while (!Thread.currentThread().isInterrupted()) {
            cycle();
        }
        throw new InterruptedException("philosopher loop interrupted");
    }

    /** État initial, émis une seule fois. Visible du package pour les tests. */
    void begin() throws InterruptedException {
        emit(EventType.THINKING);
        think();
    }

    /** Un tour complet : faim → manger → penser. Visible du package pour les tests. */
    void cycle() throws InterruptedException {
        emit(EventType.HUNGRY);
        forks.acquire();
        // Ici les fourchettes sont acquises : le finally garantit qu'elles seront rendues,
        // même si le thread est interrompu pendant le repas.
        // Si acquire() est interrompu, on n'entre pas dans le try : rien à rendre.
        try {
            emit(EventType.EATING);
            sleeper.sleep(randomBetween(props.eatMin(), props.eatMax()));
        } finally {
            forks.release();
        }
        emit(EventType.DONE); // après release : DONE signifie "fourchettes libérées"
        think();
    }

    private void think() throws InterruptedException {
        sleeper.sleep(randomBetween(props.thinkMin(), props.thinkMax()));
    }

    /** Chaque transition est un événement local : on fait avancer l'horloge puis on l'annonce. */
    private void emit(EventType type) {
        long lamport = clock.tick();
        monitor.send(new Event(props.id(), type, lamport, System.currentTimeMillis()));
    }

    /** Durée aléatoire uniforme dans [min, max], à la milliseconde. */
    private static Duration randomBetween(Duration min, Duration max) {
        long millis = ThreadLocalRandom.current().nextLong(min.toMillis(), max.toMillis() + 1);
        return Duration.ofMillis(millis);
    }
}
