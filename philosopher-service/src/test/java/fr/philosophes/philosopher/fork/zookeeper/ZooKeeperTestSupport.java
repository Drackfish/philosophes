package fr.philosophes.philosopher.fork.zookeeper;

import fr.philosophes.philosopher.Sleeper;
import org.apache.curator.framework.CuratorFramework;
import org.apache.curator.framework.CuratorFrameworkFactory;
import org.apache.curator.retry.ExponentialBackoffRetry;
import org.apache.curator.test.TestingServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

// vrai serveur ZooKeeper embarqué (curator-test) ; un client Curator = une session = un microservice philosophe
abstract class ZooKeeperTestSupport {

    static final int N = 5;
    static final Duration RETRY = Duration.ofMillis(50);

    static {
        // commande « mntr » (compteurs de paquets) autorisée sur le serveur de test
        System.setProperty("zookeeper.4lw.commands.whitelist", "*");
    }

    TestingServer server;
    private final List<CuratorFramework> clients = new ArrayList<>();

    @BeforeEach
    void startServer() throws Exception {
        server = new TestingServer(true);
    }

    @AfterEach
    void stopServer() throws Exception {
        for (CuratorFramework c : clients) {
            c.close(); // ferme la session : ses nœuds éphémères (verrous) disparaissent
        }
        server.close();
    }

    CuratorFramework newClient() {
        CuratorFramework client = CuratorFrameworkFactory.builder()
                .connectString(server.getConnectString())
                .sessionTimeoutMs(10_000)
                .connectionTimeoutMs(5_000)
                .retryPolicy(new ExponentialBackoffRetry(100, 10))
                .build();
        client.start();
        clients.add(client);
        return client;
    }

    ZooKeeperForkStrategy philosopher(int id, PairRule rule) {
        return philosopher(newClient(), id, rule);
    }

    ZooKeeperForkStrategy philosopher(CuratorFramework client, int id, PairRule rule) {
        return new ZooKeeperForkStrategy(client, id, N, rule, Sleeper.real(), RETRY);
    }
}
