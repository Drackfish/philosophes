package fr.philosophes.philosopher.fork;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

// faux serveur (MockRestServiceServer), comme HttpMonitorClientTest : aucune vraie requête
class HttpPairSupervisorClientTest {

    private MockRestServiceServer server;
    private HttpPairSupervisorClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://supervisor");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new HttpPairSupervisorClient(builder.build());
    }

    @Test
    void acquirePairPostsToPairEndpointAndReturnsTrueOn200() {
        server.expect(requestTo("http://supervisor/pairs/3/acquire"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess());

        assertThat(client.acquirePair(3)).isTrue();
        server.verify();
    }

    @Test
    void conflictMeansRefused() {
        server.expect(requestTo("http://supervisor/pairs/3/acquire")).andRespond(withStatus(HttpStatus.CONFLICT));

        assertThat(client.acquirePair(3)).isFalse();
        server.verify();
    }

    @Test
    void otherErrorsAreTreatedAsRefusalNotThrown() {
        server.expect(requestTo("http://supervisor/pairs/3/acquire")).andRespond(withServerError());
        server.expect(requestTo("http://supervisor/pairs/9/acquire")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(client.acquirePair(3)).isFalse();
        assertThat(client.acquirePair(9)).isFalse();
        server.verify();
    }

    @Test
    void releasePairPostsToPairEndpoint() {
        server.expect(requestTo("http://supervisor/pairs/3/release"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess());

        client.releasePair(3);
        server.verify();
    }

    @Test
    void releaseErrorIsLoggedNotThrown() {
        server.expect(requestTo("http://supervisor/pairs/3/release")).andRespond(withServerError());

        assertThatCode(() -> client.releasePair(3)).doesNotThrowAnyException();
        server.verify();
    }
}
