package fr.philosophes.philosopher.fork.zookeeper;

// règle d'attribution (3.4) : Pi demande Fi + la fourchette k != i la moins demandée ; égalité -> plus petit numéro
// classe pure, sans ZooKeeper : reçoit les comptes, renvoie la paire
// heuristique seulement : les comptes peuvent changer avant la prise des verrous ;
// la sûreté et l'absence d'interblocage viennent des verrous pris dans l'ordre croissant, pas d'ici
public final class LeastRequestedPairRule {

    private LeastRequestedPairRule() {
    }

    /**
     * @param self         id du philosophe i (il veut toujours Fi)
     * @param participants participants[k] = détenteur + demandeurs en attente du verrou de Fk ; participants[self] ignoré
     * @return la paire triée par ordre croissant (= ordre de prise des verrous)
     */
    public static int[] choose(int self, int[] participants) {
        int n = participants.length;
        if (n < 2) {
            throw new IllegalArgumentException("need at least 2 forks, got " + n);
        }
        if (self < 0 || self >= n) {
            throw new IllegalArgumentException("philosopher " + self + " has no fork among " + n);
        }
        int best = -1;
        for (int k = 0; k < n; k++) {
            if (participants[k] < 0) {
                throw new IllegalArgumentException("negative count for F" + k + ": " + participants[k]);
            }
            // < strict : à égalité, on garde le premier rencontré, donc le plus petit numéro
            if (k != self && (best == -1 || participants[k] < participants[best])) {
                best = k;
            }
        }
        return sorted(self, best);
    }

    // règle de la 3.3 par défaut (TokenProperties.pairOf) : Fi et F(i+1) mod N ; pour comparer à paires égales
    public static int[] neighbour(int self, int n) {
        if (n < 2 || self < 0 || self >= n) {
            throw new IllegalArgumentException("expected 0 <= self < n and n >= 2, got self=" + self + " n=" + n);
        }
        return sorted(self, (self + 1) % n);
    }

    static int[] sorted(int a, int b) {
        return new int[]{Math.min(a, b), Math.max(a, b)};
    }
}
