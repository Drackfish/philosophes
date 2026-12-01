package fr.philosophes.philosopher.fork;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Objects;

// bloc supervisor: de application.yml ; valeurs par défaut partout -> valide aussi en profil spoiled
@ConfigurationProperties("supervisor")
public record SupervisorProperties(
        String url,
        int forkCount,
        Duration retry,
        Duration pauseBetweenForks,
        Duration connectTimeout,
        Duration readTimeout) {

    public SupervisorProperties {
        Objects.requireNonNull(url, "supervisor.url must be set");
        if (forkCount < 2) {
            throw new IllegalArgumentException("supervisor.fork-count must be >= 2, got " + forkCount);
        }
        requirePositive("retry", retry); // 0 = boucle active sans pause
        Objects.requireNonNull(pauseBetweenForks, "supervisor.pause-between-forks must be set");
        if (pauseBetweenForks.isNegative()) {
            throw new IllegalArgumentException("supervisor.pause-between-forks must be >= 0, got " + pauseBetweenForks);
        }
        requirePositive("connect-timeout", connectTimeout);
        requirePositive("read-timeout", readTimeout);
    }

    private static void requirePositive(String name, Duration d) {
        Objects.requireNonNull(d, "supervisor." + name + " must be set");
        if (d.isNegative() || d.isZero()) {
            throw new IllegalArgumentException("supervisor." + name + " must be > 0, got " + d);
        }
    }
}
