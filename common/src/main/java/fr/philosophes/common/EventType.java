package fr.philosophes.common;

/**
 * Types d'événements envoyés par un philosophe au moniteur.
 *
 * Cycle : THINKING (une seule fois) → HUNGRY → EATING → DONE → HUNGRY → EATING → DONE → ...
 */
public enum EventType {

    /**
     * État initial, émis uniquement au démarrage du philosophe.
     * Les phases de réflexion suivantes ne sont pas signalées par THINKING mais par DONE.
     */
    THINKING,

    /** Le philosophe a faim et cherche à acquérir ses deux fourchettes. */
    HUNGRY,

    /** Le philosophe tient ses deux fourchettes et mange. */
    EATING,

    /** Fin du repas : les fourchettes sont libérées et le philosophe se remet à penser. */
    DONE
}
