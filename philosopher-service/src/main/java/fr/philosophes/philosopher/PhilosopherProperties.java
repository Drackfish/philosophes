package fr.philosophes.philosopher;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Objects;

/**
 * Configuration du philosophe, lue depuis le bloc {@code philosopher:} de application.yml
 * (lui-même alimenté par les variables d'environnement).
 *
 * Le constructeur compact refuse une configuration incohérente : l'application ne démarre
 * pas plutôt que de tourner avec des valeurs absurdes.
 */
@ConfigurationProperties("philosopher")
public record PhilosopherProperties(
        int id,
        String monitorUrl,
        Duration thinkMin,
        Duration thinkMax,
        Duration eatMin,
        Duration eatMax,
        Duration monitorConnectTimeout,
        Duration monitorReadTimeout) {

    public PhilosopherProperties {
        if (id < 0) {
            throw new IllegalArgumentException("philosopher.id must be >= 0, got " + id);
        }
        Objects.requireNonNull(monitorUrl, "philosopher.monitor-url must be set");
        checkRange("think", thinkMin, thinkMax);
        checkRange("eat", eatMin, eatMax);
        Objects.requireNonNull(monitorConnectTimeout, "philosopher.monitor-connect-timeout must be set");
        Objects.requireNonNull(monitorReadTimeout, "philosopher.monitor-read-timeout must be set");
    }

    private static void checkRange(String name, Duration min, Duration max) {
        Objects.requireNonNull(min, "philosopher." + name + "-min must be set");
        Objects.requireNonNull(max, "philosopher." + name + "-max must be set");
        if (min.isNegative() || min.compareTo(max) > 0) {
            throw new IllegalArgumentException(
                    "philosopher." + name + ": expected 0 <= min <= max, got " + min + " / " + max);
        }
    }
}
