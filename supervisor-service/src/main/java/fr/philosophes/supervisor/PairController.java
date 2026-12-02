package fr.philosophes.supervisor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

// partie 3 : le philosophe demande ses deux fourchettes Fi et F(i+1) mod N en une seule requête
// atomique seulement si forks.locking=true (3.2) ; sans verrou (3.1) la course reste possible
@RestController
@RequestMapping("/pairs")
public class PairController {

    private final ForkRegistry registry;

    public PairController(ForkRegistry registry) {
        this.registry = registry;
    }

    // 200 si les deux sont attribuées, 409 sinon (rien n'est réservé)
    @PostMapping("/{philosopherId}/acquire")
    public ResponseEntity<PairState> acquire(@PathVariable int philosopherId) {
        checkExists(philosopherId);
        boolean granted = registry.acquirePair(philosopherId);
        return ResponseEntity.status(granted ? HttpStatus.OK : HttpStatus.CONFLICT).body(snapshot(philosopherId));
    }

    // libère seulement les fourchettes que ce philosophe tient ; idempotent
    @PostMapping("/{philosopherId}/release")
    public PairState release(@PathVariable int philosopherId) {
        checkExists(philosopherId);
        registry.releasePair(philosopherId);
        return snapshot(philosopherId);
    }

    // un philosophe par fourchette : ids valides = ids de fourchette
    private void checkExists(int philosopherId) {
        if (!registry.exists(philosopherId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "unknown philosopher " + philosopherId);
        }
    }

    // relu après coup, hors verrou : affichage seulement, la décision est le code HTTP
    private PairState snapshot(int philosopherId) {
        return new PairState(philosopherId,
                fork(registry.leftFork(philosopherId)),
                fork(registry.rightFork(philosopherId)));
    }

    private ForkState fork(int forkId) {
        int owner = registry.owner(forkId);
        return owner == ForkRegistry.FREE
                ? new ForkState(forkId, true, null)
                : new ForkState(forkId, false, owner);
    }
}
