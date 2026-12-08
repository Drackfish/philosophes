package fr.philosophes.philosopher.fork.token;

import java.util.Comparator;

// demande en attente, transportée dans la file du jeton
public record PendingRequest(int philosopherId, long seq, long ts) {

    // équité : plus ancien horodatage d'abord ; égalité -> plus petit id (ordre total)
    static final Comparator<PendingRequest> OLDEST_FIRST =
            Comparator.comparingLong((PendingRequest r) -> r.ts()).thenComparingInt(r -> r.philosopherId());
}
