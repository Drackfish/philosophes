package fr.philosophes.philosopher.fork.token;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

// bloc token: ; peers et forks vides par défaut -> valide aussi hors profil token
@ConfigurationProperties("token")
public record TokenProperties(
        List<String> peers, // URL de chaque philosophe, index = id ; N = taille
        List<Integer> forks, // paire quelconque ; vide -> (id, id+1 mod N)
        Duration requestRetry, // renvoi de la demande si le jeton ne vient pas
        Duration sendRetry, // attente entre 2 essais d'envoi d'un jeton
        Duration connectTimeout,
        Duration readTimeout) {

    public TokenProperties {
        peers = peers == null ? List.of() : List.copyOf(peers);
        forks = forks == null ? List.of() : List.copyOf(forks);
        requirePositive("request-retry", requestRetry);
        requirePositive("send-retry", sendRetry);
        requirePositive("connect-timeout", connectTimeout);
        requirePositive("read-timeout", readTimeout);
    }

    // règle d'attribution ; triée -> ordre de prise croissant
    public int[] pairOf(int id) {
        int n = peers.size();
        if (n < 2) {
            throw new IllegalArgumentException("token.peers must list >= 2 philosophers, got " + n);
        }
        if (id >= n) {
            throw new IllegalArgumentException("philosopher.id must be < " + n + " (token.peers), got " + id);
        }
        if (forks.isEmpty()) {
            return sorted(id, (id + 1) % n);
        }
        if (forks.size() != 2) {
            throw new IllegalArgumentException("token.forks must contain 2 forks, got " + forks);
        }
        int a = forks.get(0);
        int b = forks.get(1);
        if (a == b || a < 0 || b < 0 || a >= n || b >= n) {
            throw new IllegalArgumentException("token.forks: expected 2 distinct forks in [0, " + n + "), got " + forks);
        }
        return sorted(a, b);
    }

    private static int[] sorted(int a, int b) {
        return new int[]{Math.min(a, b), Math.max(a, b)};
    }

    private static void requirePositive(String name, Duration d) {
        Objects.requireNonNull(d, "token." + name + " must be set");
        if (d.isNegative() || d.isZero()) {
            throw new IllegalArgumentException("token." + name + " must be > 0, got " + d);
        }
    }
}
