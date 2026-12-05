package fr.philosophes.philosopher.fork.token;

import fr.philosophes.philosopher.MonitorClient;
import fr.philosophes.philosopher.PhilosopherApplication;
import fr.philosophes.philosopher.fork.ForkStrategy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

// 3 vrais philosophes (contextes Spring complets, profil token) qui se parlent en HTTP sur localhost
// paires (0,1) (1,2) (0,2) : chaque paire en conflit avec les 2 autres -> les jetons doivent circuler
class TokenHttpIntegrationTest {

    private static final int N = 3;
    private static final int MEALS = 10;
    private static final int FREE = -1;

    private final AtomicIntegerArray users = new AtomicIntegerArray(N); // qui mange avec chaque fourchette
    private final AtomicIntegerArray meals = new AtomicIntegerArray(N);
    private final AtomicReference<String> violation = new AtomicReference<>();
    private final List<ConfigurableApplicationContext> philosophers = new ArrayList<>();

    @AfterEach
    void stopAll() {
        philosophers.forEach(ConfigurableApplicationContext::close);
    }

    @Test
    void philosophersShareForksOverHttpWithoutConflict() throws Exception {
        for (int f = 0; f < N; f++) {
            users.set(f, FREE);
        }
        int[] ports = freePorts();
        String peers = String.join(",", IntStream.of(ports).mapToObj(p -> "http://localhost:" + p).toList());

        for (int id = 0; id < N; id++) {
            philosophers.add(start(id, ports[id], peers));
        }

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!everyoneAte() && violation.get() == null && System.nanoTime() < deadline) {
            Thread.sleep(50);
        }

        assertThat(violation.get()).as("safety").isNull();
        for (int i = 0; i < N; i++) {
            assertThat(meals.get(i)).as("meals of P" + i).isGreaterThanOrEqualTo(MEALS);
        }
    }

    private ConfigurableApplicationContext start(int id, int port, String peers) {
        return new SpringApplicationBuilder(PhilosopherApplication.class)
                .profiles("token")
                .initializers(ctx -> {
                    GenericApplicationContext context = (GenericApplicationContext) ctx;
                    // moniteur inutile ici ; la boucle passe par CheckedForks
                    context.registerBean("silentMonitor", MonitorClient.class, () -> event -> {
                    }, bd -> bd.setPrimary(true));
                    context.registerBean("checkedForks", ForkStrategy.class,
                            () -> new CheckedForks(id, context.getBean(TokenNode.class)), bd -> bd.setPrimary(true));
                })
                // ligne de commande : priorité sur application.yml
                .run("--server.port=" + port,
                        "--philosopher.id=" + id,
                        "--token.peers=" + peers,
                        "--philosopher.think-min=0ms", "--philosopher.think-max=5ms",
                        "--philosopher.eat-min=1ms", "--philosopher.eat-max=5ms",
                        "--token.request-retry=100ms", "--token.send-retry=50ms");
    }

    private boolean everyoneAte() {
        for (int i = 0; i < N; i++) {
            if (meals.get(i) < MEALS) {
                return false;
            }
        }
        return true;
    }

    // ports libres choisis avant le démarrage : chaque philosophe doit connaître l'URL des autres
    private static int[] freePorts() throws IOException {
        int[] ports = new int[N];
        List<ServerSocket> sockets = new ArrayList<>();
        try {
            for (int i = 0; i < N; i++) {
                ServerSocket socket = new ServerSocket(0);
                sockets.add(socket);
                ports[i] = socket.getLocalPort();
            }
        } finally {
            for (ServerSocket socket : sockets) {
                socket.close();
            }
        }
        return ports;
    }

    // entre la boucle et TokenNode : vérifie l'exclusion pendant toute la durée de possession
    private final class CheckedForks implements ForkStrategy {

        private final int id;
        private final TokenNode node;

        CheckedForks(int id, TokenNode node) {
            this.id = id;
            this.node = node;
        }

        @Override
        public void acquire() throws InterruptedException {
            node.acquire();
            for (int f : node.pair()) {
                if (!users.compareAndSet(f, FREE, id)) {
                    violation.compareAndSet(null, "F" + f + " used by P" + id + " and P" + users.get(f));
                }
            }
            meals.incrementAndGet(id);
        }

        @Override
        public void release() {
            for (int f : node.pair()) {
                users.compareAndSet(f, id, FREE);
            }
            node.release();
        }
    }
}
