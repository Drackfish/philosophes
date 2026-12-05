package fr.philosophes.philosopher.fork.token;

import fr.philosophes.common.LamportClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class TokenNodeTest {

    private static final int N = 5;
    private static final Duration RETRY = Duration.ofSeconds(10); // pas de renvoi sauf test dédié

    @Mock
    private PeerTransport transport;

    private final LamportClock clock = new LamportClock();
    private Thread hungry;

    @AfterEach
    void stopHungry() {
        if (hungry != null) {
            hungry.interrupt();
        }
    }

    private TokenNode node(int id, int a, int b) {
        return node(id, a, b, RETRY);
    }

    private TokenNode node(int id, int a, int b, Duration retry) {
        return new TokenNode(id, N, new int[]{a, b}, clock, transport, retry);
    }

    private static TokenMessage token(int fork, int from, long version) {
        return new TokenMessage(fork, from, version, 1, new long[N], List.of());
    }

    // acquire bloquant : dans un thread à part
    private CompletableFuture<Void> acquireInBackground(TokenNode node) {
        CompletableFuture<Void> done = new CompletableFuture<>();
        hungry = new Thread(() -> {
            try {
                node.acquire();
                done.complete(null);
            } catch (InterruptedException e) {
                done.completeExceptionally(e);
            }
        });
        hungry.start();
        return done;
    }

    private TokenMessage sentToken(int to) {
        ArgumentCaptor<TokenMessage> sent = ArgumentCaptor.forClass(TokenMessage.class);
        verify(transport, timeout(1_000)).sendToken(eq(to), sent.capture());
        return sent.getValue();
    }

    @Test
    void startsWithItsOwnTokenOnly() {
        TokenNode p1 = node(1, 1, 2);

        assertThat(p1.holds(1)).isTrue();
        assertThat(p1.holds(2)).isFalse();
    }

    @Test
    void pairIsTakenInIncreasingOrder() {
        assertThat(node(4, 4, 0).pair()).containsExactly(0, 4);
    }

    @Test
    void hungryPhilosopherBroadcastsATimestampedRequestForTheMissingToken() throws Exception {
        TokenNode p1 = node(1, 1, 2);
        clock.tick(); // horloge à 1 avant la demande

        CompletableFuture<Void> done = acquireInBackground(p1);

        verify(transport, timeout(1_000)).broadcast(new RequestMessage(2, 1, 1, 2)); // F2, P1, n°1, Lamport 2
        assertThat(done).isNotDone();

        p1.onToken(token(2, 2, 1));

        done.get(1, TimeUnit.SECONDS);
        assertThat(p1.holds(1)).isTrue();
        assertThat(p1.holds(2)).isTrue();
    }

    @Test
    void receivingAMessageAdvancesTheLamportClock() {
        TokenNode p1 = node(1, 1, 2);

        p1.onRequest(new RequestMessage(3, 3, 1, 41));

        assertThat(clock.get()).isEqualTo(42); // max(0, 41) + 1
    }

    @Test
    void idleHolderGivesItsTokenImmediately() {
        TokenNode p1 = node(1, 1, 2);

        p1.onRequest(new RequestMessage(1, 0, 1, 5));

        TokenMessage sent = sentToken(0);
        assertThat(sent.fork()).isEqualTo(1);
        assertThat(sent.version()).isEqualTo(1);
        assertThat(p1.holds(1)).isFalse();
    }

    @Test
    void tokenInUseIsKeptUntilReleaseThenGoesToTheOldestRequest() throws Exception {
        TokenNode p1 = node(1, 1, 2);
        p1.onToken(token(2, 2, 1));
        p1.acquire(); // tient F1 et F2 : mange

        p1.onRequest(new RequestMessage(1, 3, 1, 10));
        p1.onRequest(new RequestMessage(1, 0, 1, 5)); // arrivée après, mais plus ancienne
        verify(transport, never()).sendToken(anyInt(), any());

        p1.release();

        TokenMessage sent = sentToken(0);
        assertThat(sent.fork()).isEqualTo(1);
        assertThat(sent.queue()).containsExactly(new PendingRequest(3, 1, 10)); // P3 servi ensuite
    }

    @Test
    void equalTimestampsAreBrokenByTheSmallestId() throws Exception {
        TokenNode p1 = node(1, 1, 2);
        p1.onToken(token(2, 2, 1));
        p1.acquire();
        p1.onRequest(new RequestMessage(1, 4, 1, 7));
        p1.onRequest(new RequestMessage(1, 0, 1, 7));

        p1.release();

        sentToken(0);
    }

    @Test
    void duplicateRequestIsServedOnce() throws Exception {
        TokenNode p1 = node(1, 1, 2);
        p1.onToken(token(2, 2, 1));
        p1.acquire();
        RequestMessage request = new RequestMessage(1, 0, 1, 5);
        p1.onRequest(request);
        p1.onRequest(request); // renvoi

        p1.release();

        assertThat(sentToken(0).queue()).isEmpty();
        verify(transport, times(1)).sendToken(anyInt(), any());
    }

    @Test
    void lateDuplicateOfATokenIsIgnored() {
        TokenNode p0 = node(0, 0, 1);
        TokenMessage f2 = token(2, 2, 1);
        p0.onToken(f2); // pas affamé de F2 : gardé
        p0.onRequest(new RequestMessage(2, 3, 1, 9));
        sentToken(3); // F2 repart vers P3

        p0.onToken(f2); // doublon en retard : même version

        assertThat(p0.holds(2)).isFalse(); // sinon F2 existerait en 2 exemplaires
    }

    @Test
    void higherForkHeldIdleIsGivenAwayWhileWaitingForTheLowerOne() {
        TokenNode p4 = node(4, 4, 0); // tient F4, doit d'abord obtenir F0
        acquireInBackground(p4);
        verify(transport, timeout(1_000)).broadcast(new RequestMessage(0, 4, 1, 1));

        p4.onRequest(new RequestMessage(4, 3, 1, 2));

        sentToken(3); // pas de possession de F4 en attendant F0 : pas d'attente circulaire
    }

    @Test
    void lowerForkHeldWhileWaitingForTheHigherOneIsKept() {
        TokenNode p0 = node(0, 0, 1);
        acquireInBackground(p0);
        verify(transport, timeout(1_000)).broadcast(new RequestMessage(1, 0, 1, 1));

        p0.onRequest(new RequestMessage(0, 4, 1, 2));

        verify(transport, never()).sendToken(anyInt(), any());
    }

    @Test
    void interruptedWhileWaitingGivesBackWhatItHeld() throws Exception {
        TokenNode p0 = node(0, 0, 1);
        CompletableFuture<Void> done = acquireInBackground(p0);
        verify(transport, timeout(1_000)).broadcast(new RequestMessage(1, 0, 1, 1));
        p0.onRequest(new RequestMessage(0, 4, 1, 2));

        hungry.interrupt();

        sentToken(4);
        assertThatThrownBy(() -> done.get(1, TimeUnit.SECONDS)).hasCauseInstanceOf(InterruptedException.class);
    }

    @Test
    void requestIsResentWithTheSameNumberUntilTheTokenComes() {
        TokenNode p1 = node(1, 1, 2, Duration.ofMillis(20));

        acquireInBackground(p1);

        verify(transport, timeout(1_000).atLeast(3)).broadcast(new RequestMessage(2, 1, 1, 1));
    }

    @Test
    void unknownForkOrPhilosopherIsRejected() {
        TokenNode p1 = node(1, 1, 2);

        assertThatThrownBy(() -> p1.onRequest(new RequestMessage(N, 0, 1, 1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> p1.onRequest(new RequestMessage(0, -1, 1, 1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> p1.onToken(new TokenMessage(2, 2, 1, 1, new long[2], List.of())))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void invalidPairIsRejected() {
        assertThatThrownBy(() -> node(1, 2, 2)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> node(1, 1, N)).isInstanceOf(IllegalArgumentException.class);
    }
}
