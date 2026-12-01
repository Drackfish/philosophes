package fr.philosophes.philosopher;

import fr.philosophes.common.Event;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;

import static fr.philosophes.common.EventType.HUNGRY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Moniteur "muet" : un vrai ServerSocket local qui accepte la connexion TCP
 * mais n'envoie jamais de réponse. Contrairement à un port fermé (connexion refusée
 * immédiatement), c'est le timeout de LECTURE qui doit débloquer le philosophe.
 */
class HttpMonitorClientTimeoutTest {

    private static final Duration TIMEOUT = Duration.ofMillis(500); // valeur par défaut de la config

    private ServerSocket silentServer;
    private final List<Socket> accepted = new CopyOnWriteArrayList<>();
    private Thread acceptor;

    @BeforeEach
    void startSilentServer() throws IOException {
        silentServer = new ServerSocket(0, 50, InetAddress.getLoopbackAddress()); // port libre choisi par l'OS
        acceptor = new Thread(() -> {
            try {
                while (true) {
                    accepted.add(silentServer.accept()); // accepte, garde le socket ouvert, ne répond pas
                }
            } catch (IOException closed) {
                // serveur fermé en fin de test
            }
        }, "silent-monitor");
        acceptor.start();
    }

    @AfterEach
    void stopSilentServer() throws Exception {
        silentServer.close();
        for (Socket s : accepted) {
            s.close();
        }
        acceptor.join(1_000);
    }

    @Test
    void sendReturnsWithinOneSecondWhenMonitorNeverAnswers() {
        String url = "http://localhost:" + silentServer.getLocalPort();
        HttpMonitorClient client = new HttpMonitorClient(
                HttpMonitorClient.createRestClient(url, TIMEOUT, TIMEOUT));

        long start = System.nanoTime();
        assertThatCode(() -> client.send(new Event(0, HUNGRY, 1, 0))).doesNotThrowAnyException();
        long elapsedMs = Duration.ofNanos(System.nanoTime() - start).toMillis();

        assertThat(accepted).as("la connexion a bien été établie").isNotEmpty();
        // >= ~timeout : on a vraiment attendu la réponse (ce n'est pas un refus immédiat)
        assertThat(elapsedMs).isGreaterThanOrEqualTo(TIMEOUT.toMillis() - 50).isLessThan(1_000);
    }
}
