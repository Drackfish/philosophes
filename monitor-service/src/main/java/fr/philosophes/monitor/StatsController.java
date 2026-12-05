package fr.philosophes.monitor;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// mesures pour comparer les parties (3.3 jetons / 3.4 ZooKeeper) ; recalculées à chaque appel depuis l'historique
@RestController
public class StatsController {

    private final EventStore store;

    public StatsController(EventStore store) {
        this.store = store;
    }

    // attente HUNGRY -> EATING par philosophe (repas, moyenne, max en ms) et sur l'ensemble
    @GetMapping("/stats/waits")
    public WaitTimes.Report waits() {
        return WaitTimes.compute(store.history());
    }
}
