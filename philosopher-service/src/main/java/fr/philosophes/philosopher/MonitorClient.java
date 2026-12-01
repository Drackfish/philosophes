package fr.philosophes.philosopher;

import fr.philosophes.common.Event;

/**
 * Envoi des événements au moniteur.
 *
 * Contrat : {@link #send(Event)} ne lève jamais d'exception. Le moniteur n'est qu'un
 * observateur ; s'il est en panne, le philosophe doit continuer à vivre.
 */
public interface MonitorClient {

    void send(Event event);
}
