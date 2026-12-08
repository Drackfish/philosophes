package fr.philosophes.philosopher;

import fr.philosophes.common.Event;
import fr.philosophes.philosopher.fork.ForkStrategy;
import fr.philosophes.philosopher.fork.zookeeper.ZooKeeperForkStrategy;
import org.apache.curator.test.TestingServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static fr.philosophes.common.EventType.EATING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

// le profil zookeeper câble la stratégie sur un vrai serveur ZooKeeper embarqué ; moniteur mocké
@SpringBootTest(properties = {"philosopher.id=3", "philosopher.think-min=10ms", "philosopher.think-max=20ms",
        "philosopher.eat-min=10ms", "philosopher.eat-max=20ms"})
@ActiveProfiles("zookeeper")
class ZooKeeperProfileTest {

    private static final TestingServer SERVER = startServer();

    @MockitoBean
    private MonitorClient monitor;

    @Autowired
    private ForkStrategy forks;

    private static TestingServer startServer() {
        try {
            return new TestingServer(true);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void zookeeper(DynamicPropertyRegistry registry) {
        registry.add("zookeeper.connect-string", () -> SERVER.getConnectString());
    }

    @AfterAll
    static void stopServer() throws Exception {
        SERVER.close();
    }

    @Test
    void zookeeperProfileUsesTheZooKeeperStrategy() {
        assertThat(forks).isInstanceOf(ZooKeeperForkStrategy.class);
    }

    @Test
    void philosopherEatsThroughZooKeeperLocks() {
        verify(monitor, timeout(10_000)).send(argThat((Event e) -> e.type() == EATING && e.philosopherId() == 3));
    }
}
