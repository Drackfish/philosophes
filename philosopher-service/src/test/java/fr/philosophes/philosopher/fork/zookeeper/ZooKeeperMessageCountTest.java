package fr.philosophes.philosopher.fork.zookeeper;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// mesure pour la comparaison avec la 3.3 : paquets reçus par le serveur ZooKeeper par repas
// lu avec la commande « mntr » (zk_packets_received) avant et après un dîner ; à comparer à TokenMessageCountTest
class ZooKeeperMessageCountTest extends ZooKeeperTestSupport {

    private static final Logger log = LoggerFactory.getLogger(ZooKeeperMessageCountTest.class);
    private static final int MEALS = 30; // comme TokenProtocolConcurrencyTest

    @Test
    void neighbourPairsMessagesPerMeal() throws Exception {
        measure(PairRule.NEIGHBOUR);
    }

    @Test
    void leastRequestedPairsMessagesPerMeal() throws Exception {
        measure(PairRule.LEAST_REQUESTED); // + N-1 lectures de participants par demande
    }

    private void measure(PairRule rule) throws Exception {
        List<ZooKeeperForkStrategy> philosophers = new ArrayList<>();
        for (int i = 0; i < N; i++) {
            philosophers.add(philosopher(i, rule));
        }
        long before = packetsReceived();

        ZooKeeperDinner.Result r = ZooKeeperDinner.run(philosophers, MEALS, null);

        long packets = packetsReceived() - before;
        ZooKeeperConcurrencyTest.assertSafeAndLive(r, MEALS);
        double perMeal = (double) packets / (N * MEALS);
        // inclut les pings de session ; n'inclut pas les notifications (watch) envoyées par le serveur
        log.info("[mesure 3.4] rule={} : {} requests to ZooKeeper for {} meals = {} per meal, {} ms",
                rule, packets, N * MEALS, String.format("%.1f", perMeal), r.elapsedMs());
        assertThat(packets).isPositive();
    }

    private long packetsReceived() throws Exception {
        for (String line : fourLetterWord("mntr")) {
            if (line.startsWith("zk_packets_received")) {
                return Long.parseLong(line.split("\\s+")[1]);
            }
        }
        throw new IllegalStateException("zk_packets_received not found in mntr");
    }

    // commande de supervision ZooKeeper : texte envoyé sur le port client, réponse lue jusqu'à la fermeture
    private List<String> fourLetterWord(String command) throws Exception {
        try (Socket socket = new Socket("localhost", server.getPort())) {
            OutputStream out = socket.getOutputStream();
            out.write(command.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
            return in.lines().toList();
        }
    }
}
