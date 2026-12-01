package fr.philosophes.monitor;

import fr.philosophes.common.Event;
import fr.philosophes.common.EventType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// @Controller (pas @RestController) : String renvoyée = nom de vue -> templates/<nom>.html
@Controller
public class DashboardController {

    static final int HISTORY_SIZE = 50;

    // withZone obligatoire : Instant sans fuseau ; immuable -> thread-safe, 1 seule instance
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
            .withZone(ZoneId.systemDefault());

    private final EventStore store;

    public DashboardController(EventStore store) {
        this.store = store;
    }

    // version d'affichage d'un Event : heure déjà formatée ; public : lue par Thymeleaf
    public record HistoryRow(long lamport, int philosopherId, EventType type, String time) {
        static HistoryRow of(Event e) {
            // ms depuis 1970 -> Instant -> "HH:mm:ss.SSS"
            return new HistoryRow(e.lamport(), e.philosopherId(), e.type(),
                    TIME.format(Instant.ofEpochMilli(e.wallClock())));
        }
    }

    @GetMapping("/")
    public String dashboard(Model model) {
        // copie : toList() non modifiable
        List<HistoryRow> rows = new ArrayList<>(store.recentHistory(HISTORY_SIZE).stream()
                .map(e -> HistoryRow.of(e))
                .toList());
        Collections.reverse(rows); // plus récent en haut ; List.reversed() = Java 21
        model.addAttribute("philosophers", store.currentStates());
        model.addAttribute("history", rows);
        return "dashboard"; // -> templates/dashboard.html
    }
}
