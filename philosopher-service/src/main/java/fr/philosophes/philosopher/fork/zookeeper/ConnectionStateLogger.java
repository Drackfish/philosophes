package fr.philosophes.philosopher.fork.zookeeper;

import org.apache.curator.framework.CuratorFramework;
import org.apache.curator.framework.state.ConnectionState;
import org.apache.curator.framework.state.ConnectionStateListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// SUSPENDED : connexion coupée, la session vit encore (verrous a priori conservés, mais incertains)
// LOST : session expirée -> nœuds éphémères supprimés -> les verrous tenus sont PERDUS, sans que le philosophe le sache
// limite des verrous distribués, discutée dans le rapport (jeton de clôture / fencing token) : on se contente de loguer
public class ConnectionStateLogger implements ConnectionStateListener {

    private static final Logger log = LoggerFactory.getLogger(ConnectionStateLogger.class);

    private final int philosopherId;

    public ConnectionStateLogger(int philosopherId) {
        this.philosopherId = philosopherId;
    }

    @Override
    public void stateChanged(CuratorFramework client, ConnectionState newState) {
        switch (newState) {
            case SUSPENDED -> log.warn("P{}: ZooKeeper connection SUSPENDED, locks held may be uncertain", philosopherId);
            case LOST -> log.warn("P{}: ZooKeeper session LOST, locks held are gone", philosopherId);
            default -> log.info("P{}: ZooKeeper connection {}", philosopherId, newState);
        }
    }
}
