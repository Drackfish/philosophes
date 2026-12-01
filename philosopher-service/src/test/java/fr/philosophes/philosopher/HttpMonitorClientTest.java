package fr.philosophes.philosopher;

import fr.philosophes.common.Event;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static fr.philosophes.common.EventType.EATING;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Le RestClient est branché sur un faux serveur (MockRestServiceServer) : aucune vraie requête. */
class HttpMonitorClientTest {

    private static final Event EVENT = new Event(3, EATING, 7, 1700000000000L);

    private MockRestServiceServer server;
    private HttpMonitorClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://monitor");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new HttpMonitorClient(builder.build());
    }

    @Test
    void postsEventAsJsonToEventsEndpoint() {
        server.expect(requestTo("http://monitor/events"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"philosopherId": 3, "type": "EATING", "lamport": 7, "wallClock": 1700000000000}
                        """))
                .andRespond(withStatus(HttpStatus.ACCEPTED));

        client.send(EVENT);

        server.verify();
    }

    @Test
    void acceptsAny2xxResponse() {
        server.expect(requestTo("http://monitor/events")).andRespond(withStatus(HttpStatus.ACCEPTED));
        server.expect(requestTo("http://monitor/events")).andRespond(withSuccess());

        assertThatCode(() -> {
            client.send(EVENT); // 202
            client.send(EVENT); // 200
        }).doesNotThrowAnyException();
        server.verify();
    }

    @Test
    void serverErrorIsLoggedNotThrown() {
        server.expect(requestTo("http://monitor/events")).andRespond(withServerError());

        assertThatCode(() -> client.send(EVENT)).doesNotThrowAnyException();
        server.verify();
    }

    @Test
    void clientErrorIsLoggedNotThrown() {
        server.expect(requestTo("http://monitor/events")).andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatCode(() -> client.send(EVENT)).doesNotThrowAnyException();
        server.verify();
    }
}
