package fr.philosophes.common;

import java.util.Objects;

/**
 * Événement envoyé par un philosophe au moniteur.
 *
 * @param philosopherId identifiant du philosophe (>= 0)
 * @param type          type d'événement
 * @param lamport       valeur de l'horloge de Lamport du philosophe au moment de l'événement
 * @param wallClock     heure physique en millisecondes depuis l'epoch (System.currentTimeMillis()),
 *                      gardée pour comparer ordre logique et ordre physique
 */
public record Event(int philosopherId, EventType type, long lamport, long wallClock) {

    /** Constructeur compact : rejette les événements incohérents dès leur création. */
    public Event {
        Objects.requireNonNull(type, "type must not be null");
        if (philosopherId < 0) {
            throw new IllegalArgumentException("philosopherId must be >= 0, got " + philosopherId);
        }
        if (lamport < 0) {
            throw new IllegalArgumentException("lamport must be >= 0, got " + lamport);
        }
    }
}
