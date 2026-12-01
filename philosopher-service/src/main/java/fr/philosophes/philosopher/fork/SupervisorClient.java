package fr.philosophes.philosopher.fork;

// accès au supervisor-service ; interface -> faux superviseur en mémoire dans les tests
public interface SupervisorClient {

    // GET /forks/{id} ; false aussi si superviseur injoignable
    boolean isFree(int forkId);

    // POST /forks/{id}/acquire ; true = 200, false = 409 ou erreur
    boolean acquire(int forkId, int philosopherId);

    // POST /forks/{id}/release ; erreur loguée, jamais levée
    void release(int forkId);
}
