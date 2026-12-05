package fr.philosophes.philosopher.fork;

// partie 3 : accès aux endpoints /pairs du superviseur ; le superviseur calcule lui-même Fi et F(i+1) mod N
// interface séparée de SupervisorClient (partie 2) : la partie 2 n'est pas modifiée ; mockée dans les tests
public interface PairSupervisorClient {

    // POST /pairs/{p}/acquire ; true = 200 (les deux fourchettes), false = 409 ou erreur
    boolean acquirePair(int philosopherId);

    // POST /pairs/{p}/release ; erreur loguée, jamais levée
    void releasePair(int philosopherId);
}
