package fr.philosophes.philosopher.fork;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

// RestClient construit par HttpSupervisorClient.createRestClient : mêmes timeouts que la partie 2
public class HttpPairSupervisorClient implements PairSupervisorClient {

    private static final Logger log = LoggerFactory.getLogger(HttpPairSupervisorClient.class);

    private final RestClient restClient;

    public HttpPairSupervisorClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public boolean acquirePair(int philosopherId) {
        try {
            restClient.post()
                    .uri("/pairs/{p}/acquire", philosopherId)
                    .retrieve()
                    .toBodilessEntity(); // le corps (PairState) ne sert qu'à l'affichage
            return true;
        } catch (HttpClientErrorException.Conflict e) {
            return false; // 409 : une des deux fourchettes est prise, rien n'a été réservé
        } catch (RestClientException e) {
            // 404 (id >= N), 5xx, timeout : traité comme un refus, le philosophe réessaiera
            // limite : timeout après attribution côté superviseur -> paire perdue (résilience, partie 4)
            log.warn("Pair for philosopher {} not acquired: {}", philosopherId, e.getMessage());
            return false;
        }
    }

    @Override
    public void releasePair(int philosopherId) {
        try {
            restClient.post()
                    .uri("/pairs/{p}/release", philosopherId)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            log.warn("Pair for philosopher {} not released: {}", philosopherId, e.getMessage());
        }
    }
}
