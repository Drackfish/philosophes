package fr.philosophes.philosopher.fork;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;

public class HttpSupervisorClient implements SupervisorClient {

    private static final Logger log = LoggerFactory.getLogger(HttpSupervisorClient.class);

    // réponse de GET /forks/{id} ; même forme que ForkState du superviseur
    record ForkStateDto(int forkId, boolean free, Integer owner) {
    }

    private final RestClient restClient;

    public HttpSupervisorClient(RestClient restClient) {
        this.restClient = restClient;
    }

    // timeouts : un superviseur muet ne doit pas figer le philosophe
    public static RestClient createRestClient(String supervisorUrl, Duration connectTimeout, Duration readTimeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        return RestClient.builder()
                .baseUrl(supervisorUrl)
                .requestFactory(factory)
                .build();
    }

    @Override
    public boolean isFree(int forkId) {
        try {
            ForkStateDto state = restClient.get()
                    .uri("/forks/{id}", forkId)
                    .retrieve()
                    .body(ForkStateDto.class);
            return state != null && state.free();
        } catch (RestClientException e) {
            log.warn("Supervisor unreachable, fork {} considered busy: {}", forkId, e.getMessage());
            return false;
        }
    }

    @Override
    public boolean acquire(int forkId, int philosopherId) {
        try {
            restClient.post()
                    .uri("/forks/{id}/acquire?philosopherId={p}", forkId, philosopherId)
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (HttpClientErrorException.Conflict e) {
            return false; // 409 : déjà prise
        } catch (RestClientException e) {
            // limite : timeout après attribution côté superviseur -> fourchette perdue (résilience, 4.4)
            log.warn("Supervisor unreachable, fork {} not acquired: {}", forkId, e.getMessage());
            return false;
        }
    }

    @Override
    public void release(int forkId) {
        try {
            restClient.post()
                    .uri("/forks/{id}/release", forkId)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            log.warn("Supervisor unreachable, fork {} not released: {}", forkId, e.getMessage());
        }
    }
}
