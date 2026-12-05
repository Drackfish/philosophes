package fr.philosophes.philosopher.fork.token;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

// faux serveurs HTTP (MockRestServiceServer) ; envois asynchrones -> verify avec délai
class HttpPeerTransportTest {

    private static final Duration WAIT = Duration.ofSeconds(2);
    private static final TokenMessage TOKEN = new TokenMessage(1, 0, 1, 5, new long[3], List.of());

    private HttpPeerTransport transport;

    @AfterEach
    void close() {
        if (transport != null) {
            transport.close();
        }
    }

    private static RestClient.Builder peer(String url) {
        return RestClient.builder().baseUrl(url);
    }

    private static void expectRequest(MockRestServiceServer server, String url) {
        server.expect(requestTo(url))
                .andExpect(method(POST))
                .andExpect(content().json("{\"fork\":2,\"from\":1,\"seq\":3,\"ts\":17}"))
                .andRespond(withStatus(HttpStatus.ACCEPTED));
    }

    @Test
    void broadcastGoesToEveryPeerButItself() {
        RestClient.Builder p0 = peer("http://p0");
        RestClient.Builder p2 = peer("http://p2");
        MockRestServiceServer server0 = MockRestServiceServer.bindTo(p0).build();
        MockRestServiceServer server2 = MockRestServiceServer.bindTo(p2).build();
        RestClient self = mock(RestClient.class);
        expectRequest(server0, "http://p0/token/requests");
        expectRequest(server2, "http://p2/token/requests");
        transport = new HttpPeerTransport(1, List.of(p0.build(), self, p2.build()), Duration.ofMillis(10));

        transport.broadcast(new RequestMessage(2, 1, 3, 17));

        server0.verify(WAIT);
        server2.verify(WAIT);
        verify(self, after(200).never()).post();
    }

    @Test
    void tokenIsResentUntilThePeerAcknowledgesIt() {
        // P1 indisponible (503) puis de retour : le jeton finit par arriver
        RestClient.Builder p1 = peer("http://p1");
        MockRestServiceServer server = MockRestServiceServer.bindTo(p1).build();
        server.expect(ExpectedCount.times(2), requestTo("http://p1/token/tokens"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo("http://p1/token/tokens")).andRespond(withSuccess());
        transport = new HttpPeerTransport(0, List.of(mock(RestClient.class), p1.build()), Duration.ofMillis(10));

        transport.sendToken(1, TOKEN);

        server.verify(WAIT);
    }

    @Test
    void messageAfterCloseIsDroppedWithoutError() {
        RestClient p1 = mock(RestClient.class);
        transport = new HttpPeerTransport(0, List.of(mock(RestClient.class), p1), Duration.ofMillis(10));
        transport.close();

        assertThatCode(() -> transport.sendToken(1, TOKEN)).doesNotThrowAnyException();
        verifyNoInteractions(p1);
    }
}
