package fr.philosophes.philosopher.fork.zookeeper;

import fr.philosophes.philosopher.PhilosopherProperties;
import fr.philosophes.philosopher.Sleeper;
import org.apache.curator.framework.CuratorFramework;
import org.apache.curator.framework.CuratorFrameworkFactory;
import org.apache.curator.retry.ExponentialBackoffRetry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("zookeeper") // partie 3.4
public class ZooKeeperConfig {

    // un client = une session ZooKeeper pour ce philosophe ; close() appelé à l'arrêt (méthode inférée)
    @Bean
    CuratorFramework curatorFramework(PhilosopherProperties props, ZooKeeperProperties zk) {
        CuratorFramework client = CuratorFrameworkFactory.builder()
                .connectString(zk.connectString())
                .sessionTimeoutMs((int) zk.sessionTimeout().toMillis())
                .connectionTimeoutMs((int) zk.connectionTimeout().toMillis())
                .retryPolicy(new ExponentialBackoffRetry(100, 10)) // opérations réessayées si la connexion saute
                .build();
        client.getConnectionStateListenable().addListener(new ConnectionStateLogger(props.id()));
        client.start(); // ne bloque pas : ZooKeeper absent au démarrage -> acquire() réessaie
        return client;
    }

    @Bean
    ZooKeeperForkStrategy zooKeeperForkStrategy(CuratorFramework client, PhilosopherProperties props,
                                                ZooKeeperProperties zk, Sleeper sleeper) {
        return new ZooKeeperForkStrategy(client, props.id(), zk.forkCount(), zk.pairRule(), sleeper, zk.retry());
    }
}
