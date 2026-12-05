package fr.philosophes.philosopher.fork.token;

import fr.philosophes.philosopher.fork.HttpSupervisorClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

public class HttpPeerTransport implements PeerTransport {

    private static final Logger log = LoggerFactory.getLogger(HttpPeerTransport.class);

    private final int selfId;
    private final List<RestClient> peers; // index = id du philosophe
    private final Duration sendRetry;
    // envois hors du verrou de TokenNode ; daemon : n'empêche pas l'arrêt de la JVM
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "token-sender");
        t.setDaemon(true);
        return t;
    });

    public HttpPeerTransport(int selfId, List<RestClient> peers, Duration sendRetry) {
        this.selfId = selfId;
        this.peers = List.copyOf(peers);
        this.sendRetry = sendRetry;
    }

    // même RestClient avec timeouts que pour le superviseur
    public static HttpPeerTransport create(int selfId, List<String> urls, Duration sendRetry,
                                           Duration connectTimeout, Duration readTimeout) {
        List<RestClient> clients = urls.stream()
                .map(url -> HttpSupervisorClient.createRestClient(url, connectTimeout, readTimeout))
                .toList();
        return new HttpPeerTransport(selfId, clients, sendRetry);
    }

    @Override
    public void broadcast(RequestMessage request) {
        for (int to = 0; to < peers.size(); to++) {
            if (to != selfId) {
                int peer = to;
                submit(() -> post(peer, "/token/requests", request));
            }
        }
    }

    @Override
    public void sendToken(int to, TokenMessage token) {
        submit(() -> deliver(to, token));
    }

    // jusqu'au 2xx ; réponse perdue -> renvoi -> doublon ignoré par le receveur (version)
    // limite : destinataire mort pour de bon -> jeton bloqué ici (résilience, partie 4)
    private void deliver(int to, TokenMessage token) {
        while (!post(to, "/token/tokens", token)) {
            try {
                Thread.sleep(sendRetry.toMillis());
            } catch (InterruptedException e) {
                log.warn("F{} for P{} not delivered: sender stopped", token.fork(), to);
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private boolean post(int to, String path, Object body) {
        try {
            peers.get(to).post().uri(path).body(body).retrieve().toBodilessEntity();
            return true;
        } catch (RestClientException e) {
            log.warn("P{} unreachable on {}: {}", to, path, e.getMessage());
            return false;
        }
    }

    private void submit(Runnable task) {
        try {
            executor.execute(task);
        } catch (RejectedExecutionException e) {
            log.warn("Transport closed, message dropped"); // arrêt du service
        }
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
