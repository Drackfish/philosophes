package fr.philosophes.philosopher.fork;

import fr.philosophes.philosopher.PhilosopherProperties;
import fr.philosophes.philosopher.Sleeper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Random;
import java.util.random.RandomGenerator;

// parties 3.1 / 3.2 : le philosophe demande ses deux fourchettes en une seule requête (tout ou rien)
// pas de possession et attente -> plus d'interblocage ; la sûreté dépend du verrou du superviseur (forks.locking)
@Component
@Profile("pair-supervisor")
public class PairSupervisorForkStrategy implements ForkStrategy {

    private static final Logger log = LoggerFactory.getLogger(PairSupervisorForkStrategy.class);

    private final PairSupervisorClient supervisor;
    private final Sleeper sleeper;
    private final int philosopherId;
    private final long retryMinMs; // 0.5 x retry
    private final long retryMaxMs; // 1.5 x retry
    private final RandomGenerator random;

    // observation de l'équité (rapport) : refus essuyés avant le dernier repas, et pire cas
    // un seul thread (la boucle du philosophe) les écrit : pas besoin de synchronisation
    private int lastRefusals;
    private int maxRefusals;

    @Autowired // 2 constructeurs : Spring prend celui-ci
    public PairSupervisorForkStrategy(PairSupervisorClient supervisor, Sleeper sleeper,
                                      PhilosopherProperties props, SupervisorProperties sup) {
        this(supervisor, sleeper, props.id(), sup.retry(), new Random());
    }

    PairSupervisorForkStrategy(PairSupervisorClient supervisor, Sleeper sleeper, int philosopherId,
                               Duration retry, RandomGenerator random) {
        this.supervisor = supervisor;
        this.sleeper = sleeper;
        this.philosopherId = philosopherId;
        this.retryMinMs = retry.toMillis() / 2;
        this.retryMaxMs = retry.toMillis() * 3 / 2;
        this.random = random;
    }

    @Override
    public void acquire() throws InterruptedException {
        int refusals = 0;
        while (!supervisor.acquirePair(philosopherId)) {
            refusals++;
            // interrompu ici : aucune fourchette tenue (tout ou rien), rien à rendre
            sleeper.sleep(randomRetryDelay());
        }
        lastRefusals = refusals;
        maxRefusals = Math.max(maxRefusals, refusals);
        log.info("Philosopher {} got its forks after {} refusal(s) (worst so far: {})",
                philosopherId, refusals, maxRefusals);
    }

    @Override
    public void release() {
        supervisor.releasePair(philosopherId);
    }

    // aléatoire : deux voisins refusés en même temps ne réessaient pas au même instant
    private Duration randomRetryDelay() {
        return Duration.ofMillis(random.nextLong(retryMinMs, retryMaxMs + 1));
    }

    int lastRefusals() {
        return lastRefusals;
    }

    int maxRefusals() {
        return maxRefusals;
    }
}
