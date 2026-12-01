package fr.philosophes.philosopher;

import fr.philosophes.common.Event;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;

/** Envoie chaque événement au moniteur par {@code POST {MONITOR_URL}/events}. */
public class HttpMonitorClient implements MonitorClient {

    private static final Logger log = LoggerFactory.getLogger(HttpMonitorClient.class);

    private final RestClient restClient;

    public HttpMonitorClient(RestClient restClient) {
        this.restClient = restClient;
    }

    /**
     * Construit le RestClient de production.
     * Sans timeouts, un moniteur qui accepte la connexion mais ne répond jamais
     * bloquerait le philosophe indéfiniment : la boucle serait figée.
     */
    public static RestClient createRestClient(String monitorUrl, Duration connectTimeout, Duration readTimeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout); // temps max pour établir la connexion TCP
        factory.setReadTimeout(readTimeout);       // temps max d'attente de la réponse
        return RestClient.builder()
                .baseUrl(monitorUrl)
                .requestFactory(factory)
                .build();
    }

    @Override
    public void send(Event event) {
        try {
            // retrieve() lève une exception pour tout statut 4xx/5xx :
            // tout 2xx (en pratique le 202 du moniteur) est donc accepté.
            restClient.post()
                    .uri("/events")
                    .body(event)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            // Couvre : moniteur injoignable, timeout, réponse 4xx/5xx.
            log.warn("Monitor unreachable, event {} lost: {}", event, e.getMessage());
        }
    }
}
