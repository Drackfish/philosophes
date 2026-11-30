package fr.philosophes.monitor;

import fr.philosophes.common.Event;
import fr.philosophes.common.EventType;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.LongAdder;

// singleton partagé par tous les threads Tomcat -> structures concurrentes, pas de verrou global
@Component
public class EventStore {

    // tri par Lamport, puis id si égalité ; (Event e) obligatoire : type non déductible avant thenComparingInt
    static final Comparator<Event> LAMPORT_ORDER = Comparator.comparingLong((Event e) -> e.lamport())
            .thenComparingInt(e -> e.philosopherId());

    private final ConcurrentLinkedQueue<Event> history = new ConcurrentLinkedQueue<>(); // tout, ordre d'arrivée
    private final ConcurrentHashMap<Integer, Event> current = new ConcurrentHashMap<>(); // dernier état / philosophe
    private final ConcurrentHashMap<Integer, LongAdder> meals = new ConcurrentHashMap<>(); // nb de DONE ; LongAdder : moins de conflits qu'AtomicLong

    public void add(Event event) {
        history.add(event);

        // merge : insère, ou combine avec l'existant ; atomique ; garde max Lamport (désordre possible)
        current.merge(event.philosopherId(), event,
                (existing, incoming) -> incoming.lamport() > existing.lamport() ? incoming : existing);

        if (event.type() == EventType.DONE) {
            // computeIfAbsent : récupère, ou crée si absent ; atomique ; 1 seul LongAdder
            meals.computeIfAbsent(event.philosopherId(), id -> new LongAdder()).increment();
        }
    }

    public List<Event> history() {
        // copie triée ; itérateur faiblement cohérent : lecture possible pendant les écritures
        return history.stream().sorted(LAMPORT_ORDER).toList();
    }

    public List<Event> recentHistory(int n) {
        List<Event> sorted = history();
        // subList(from, to) : to exclu ; max(0, ...) si moins de n événements
        return sorted.subList(Math.max(0, sorted.size() - n), sorted.size());
    }

    public long mealCount(int philosopherId) {
        LongAdder counter = meals.get(philosopherId);
        return counter == null ? 0 : counter.sum(); // sum() : additionne les cases internes
    }

    public List<PhilosopherState> currentStates() {
        return current.values().stream()
                .sorted(Comparator.comparingInt(e -> e.philosopherId()))
                .map(e -> new PhilosopherState(e.philosopherId(), e.type(), e.lamport(),
                        mealCount(e.philosopherId())))
                .toList();
    }
}
