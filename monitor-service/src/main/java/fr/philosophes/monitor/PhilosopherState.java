package fr.philosophes.monitor;

import fr.philosophes.common.EventType;

// state : dernier événement (max Lamport) ; meals : nb de DONE
public record PhilosopherState(int philosopherId, EventType state, long lamport, long meals) {
}
