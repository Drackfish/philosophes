package fr.philosophes.supervisor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/forks")
public class ForkController {

    private final ForkRegistry registry;

    public ForkController(ForkRegistry registry) {
        this.registry = registry;
    }

    @GetMapping("/{id}")
    public ForkState state(@PathVariable int id) {
        checkExists(id);
        return snapshot(id);
    }

    // 200 si attribuée, 409 si déjà prise ; philosopherId absent ou non entier -> 400 automatique
    @PostMapping("/{id}/acquire")
    public ResponseEntity<ForkState> acquire(@PathVariable int id, @RequestParam int philosopherId) {
        checkExists(id);
        if (philosopherId < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "philosopherId must be >= 0");
        }
        boolean granted = registry.acquire(id, philosopherId);
        return ResponseEntity.status(granted ? HttpStatus.OK : HttpStatus.CONFLICT).body(snapshot(id));
    }

    @PostMapping("/{id}/release")
    public ForkState release(@PathVariable int id) {
        checkExists(id);
        registry.release(id);
        return snapshot(id);
    }

    private void checkExists(int id) {
        if (!registry.exists(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "unknown fork " + id);
        }
    }

    // relu après coup, pas atomique : simple affichage
    private ForkState snapshot(int id) {
        int owner = registry.owner(id);
        return owner == ForkRegistry.FREE
                ? new ForkState(id, true, null)
                : new ForkState(id, false, owner);
    }
}
