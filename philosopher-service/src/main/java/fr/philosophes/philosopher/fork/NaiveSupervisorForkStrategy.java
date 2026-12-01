package fr.philosophes.philosopher.fork;

import fr.philosophes.philosopher.PhilosopherProperties;
import fr.philosophes.philosopher.Sleeper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.Duration;

// partie 2 : naïf, volontaire ; failles recensées par les tests (course, interblocage, famine)
@Component
@Profile("naive-supervisor")
public class NaiveSupervisorForkStrategy implements ForkStrategy {

    private final SupervisorClient supervisor;
    private final Sleeper sleeper;
    private final int philosopherId;
    private final int first;  // Fi
    private final int second; // F(i+1) mod N
    private final Duration retry;
    private final Duration pauseBetweenForks;

    @Autowired // 2 constructeurs : Spring prend celui-ci
    public NaiveSupervisorForkStrategy(SupervisorClient supervisor, Sleeper sleeper,
                                       PhilosopherProperties props, SupervisorProperties sup) {
        this(supervisor, sleeper, props.id(), sup.forkCount(), sup.retry(), sup.pauseBetweenForks());
    }

    NaiveSupervisorForkStrategy(SupervisorClient supervisor, Sleeper sleeper, int philosopherId,
                                int forkCount, Duration retry, Duration pauseBetweenForks) {
        if (philosopherId >= forkCount) {
            throw new IllegalArgumentException(
                    "philosopher.id must be < supervisor.fork-count (" + forkCount + "), got " + philosopherId);
        }
        this.supervisor = supervisor;
        this.sleeper = sleeper;
        this.philosopherId = philosopherId;
        this.first = philosopherId;
        this.second = (philosopherId + 1) % forkCount;
        this.retry = retry;
        this.pauseBetweenForks = pauseBetweenForks;
    }

    @Override
    public void acquire() throws InterruptedException {
        take(first);
        try {
            sleeper.sleep(pauseBetweenForks); // possession et attente : agrandit la fenêtre d'interblocage
            take(second);                     // garde Fi pendant l'attente de F(i+1)
        } catch (InterruptedException e) {
            supervisor.release(first); // contrat ForkStrategy : interrompu -> aucune fourchette gardée
            throw e;
        }
    }

    @Override
    public void release() {
        supervisor.release(second);
        supervisor.release(first);
    }

    // vérifier puis agir : 2 requêtes séparées ; pas de file d'attente -> le plus rapide gagne
    private void take(int forkId) throws InterruptedException {
        while (!(supervisor.isFree(forkId) && supervisor.acquire(forkId, philosopherId))) {
            sleeper.sleep(retry); // lève InterruptedException à l'arrêt
        }
    }

    int first() {
        return first;
    }

    int second() {
        return second;
    }
}
