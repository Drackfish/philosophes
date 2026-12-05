package fr.philosophes.monitor;

import fr.philosophes.common.Event;
import fr.philosophes.common.EventType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

// temps d'attente HUNGRY -> EATING, calculé à partir des événements déjà reçus : identique pour tous les profils
// (spoiled, pair-supervisor, token, zookeeper...) sans rien changer côté philosophe
// durée = écart des wallClock de deux événements DU MÊME philosophe : même horloge physique, pas de décalage entre machines
public final class WaitTimes {

    // philosopherId null : ligne « tous les philosophes »
    public record Stats(Integer philosopherId, long meals, double averageMs, long maxMs) {
    }

    public record Report(List<Stats> philosophers, Stats all) {
    }

    private WaitTimes() {
    }

    // events triés par Lamport (EventStore.history()) : pour un philosophe, son ordre local est respecté
    public static Report compute(List<Event> events) {
        Map<Integer, Long> hungrySince = new TreeMap<>();
        Map<Integer, List<Long>> waits = new TreeMap<>();
        for (Event e : events) {
            if (e.type() == EventType.HUNGRY) {
                hungrySince.put(e.philosopherId(), e.wallClock());
            } else if (e.type() == EventType.EATING) {
                Long since = hungrySince.remove(e.philosopherId()); // EATING sans HUNGRY reçu : ignoré
                if (since != null) {
                    waits.computeIfAbsent(e.philosopherId(), id -> new ArrayList<>())
                            .add(Math.max(0, e.wallClock() - since));
                }
            }
        }
        List<Stats> perPhilosopher = new ArrayList<>();
        List<Long> everything = new ArrayList<>();
        waits.forEach((id, list) -> {
            perPhilosopher.add(stats(id, list));
            everything.addAll(list);
        });
        return new Report(perPhilosopher, stats(null, everything));
    }

    private static Stats stats(Integer id, List<Long> waits) {
        long max = waits.stream().mapToLong(Long::longValue).max().orElse(0);
        double avg = waits.stream().mapToLong(Long::longValue).average().orElse(0);
        return new Stats(id, waits.size(), avg, max);
    }
}
