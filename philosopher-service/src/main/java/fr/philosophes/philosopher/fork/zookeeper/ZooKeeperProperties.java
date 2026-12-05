package fr.philosophes.philosopher.fork.zookeeper;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Objects;

// bloc zookeeper: de application.yml ; valeurs par défaut partout -> valide aussi hors profil zookeeper
@ConfigurationProperties("zookeeper")
public record ZooKeeperProperties(
        String connectString, // ex. zookeeper:2181
        int forkCount, // N fourchettes = N philosophes
        PairRule pairRule, // least-requested (défaut) ou neighbour
        Duration sessionTimeout, // au-delà, un philosophe muet est déclaré mort : ses verrous sont libérés
        Duration connectionTimeout,
        Duration retry) { // pause après une erreur ZooKeeper, avant un nouvel essai

    public ZooKeeperProperties {
        Objects.requireNonNull(connectString, "zookeeper.connect-string must be set");
        if (forkCount < 2) {
            throw new IllegalArgumentException("zookeeper.fork-count must be >= 2, got " + forkCount);
        }
        Objects.requireNonNull(pairRule, "zookeeper.pair-rule must be set");
        requirePositive("session-timeout", sessionTimeout);
        requirePositive("connection-timeout", connectionTimeout);
        requirePositive("retry", retry);
    }

    private static void requirePositive(String name, Duration d) {
        Objects.requireNonNull(d, "zookeeper." + name + " must be set");
        if (d.isNegative() || d.isZero()) {
            throw new IllegalArgumentException("zookeeper." + name + " must be > 0, got " + d);
        }
    }
}
