package fr.philosophes.monitor;

import fr.philosophes.common.Event;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class EventController {

    private final EventStore store;

    public EventController(EventStore store) {
        this.store = store;
    }

    // 202 : enregistré, rien de créé à renvoyer
    // Event invalide -> exception dans son constructeur -> Jackson échoue -> 400 automatique
    @PostMapping("/events")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void receive(@RequestBody Event event) {
        store.add(event);
    }

    @GetMapping("/events")
    public List<Event> history() {
        return store.history();
    }

    @GetMapping("/philosophers")
    public List<PhilosopherState> philosophers() {
        return store.currentStates();
    }
}
