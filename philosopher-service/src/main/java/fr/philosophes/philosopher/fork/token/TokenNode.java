package fr.philosophes.philosopher.fork.token;

import fr.philosophes.common.LamportClock;
import fr.philosophes.philosopher.fork.ForkStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

// partie 3.3 : Suzuki-Kasami, un jeton par fourchette ; Pi gère Fi au départ
// interblocage : jetons pris dans l'ordre croissant ; équité : file triée (Lamport, id)
public class TokenNode implements ForkStrategy {

    private static final Logger log = LoggerFactory.getLogger(TokenNode.class);
    private static final int NONE = -1;

    private final int id;
    private final int n;
    private final int[] pair; // triée : ordre de prise
    private final LamportClock clock;
    private final PeerTransport transport;
    private final Duration requestRetry;

    // un verrou pour tout l'état : threads HTTP (onRequest, onToken) + thread de la boucle
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition tokenArrived = lock.newCondition();

    private final Map<Integer, Token> held = new HashMap<>(); // jetons présents ici
    private final Set<Integer> inUse = new HashSet<>(); // jetons à ne pas céder
    private final long[][] requested; // [fourchette][philosophe] : dernier n° de demande vu
    private final long[][] requestTs; // horodatage de cette demande
    private final long[] lastVersion; // [fourchette] : dernière version reçue -> doublons
    private int waitingFor = NONE;

    public TokenNode(int id, int n, int[] pair, LamportClock clock, PeerTransport transport, Duration requestRetry) {
        if (n < 2 || id < 0 || id >= n) {
            throw new IllegalArgumentException("expected 0 <= id < n and n >= 2, got id=" + id + " n=" + n);
        }
        if (pair.length != 2 || pair[0] == pair[1] || !inRange(pair[0], n) || !inRange(pair[1], n)) {
            throw new IllegalArgumentException("pair must be 2 distinct forks in [0, " + n + "), got " + Arrays.toString(pair));
        }
        if (requestRetry.isNegative() || requestRetry.isZero()) {
            throw new IllegalArgumentException("requestRetry must be > 0, got " + requestRetry);
        }
        this.id = id;
        this.n = n;
        this.pair = new int[]{Math.min(pair[0], pair[1]), Math.max(pair[0], pair[1])};
        this.clock = clock;
        this.transport = transport;
        this.requestRetry = requestRetry;
        requested = new long[n][n];
        requestTs = new long[n][n];
        lastVersion = new long[n];
        Arrays.fill(lastVersion, -1);
        lastVersion[id] = 0;
        held.put(id, new Token(id, 0, new long[n], new ArrayList<>()));
    }

    // --- côté boucle du philosophe ---

    @Override
    public void acquire() throws InterruptedException {
        lock.lockInterruptibly();
        try {
            for (int fork : pair) {
                take(fork);
            }
            log.info("[L={}] P{} holds F{} and F{}", clock.get(), id, pair[0], pair[1]);
        } catch (InterruptedException e) {
            abandon();
            throw e;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void release() {
        lock.lock();
        try {
            inUse.clear();
            dispatchAll();
        } finally {
            lock.unlock();
        }
    }

    // sous verrou ; await rend le verrou pendant l'attente
    private void take(int fork) throws InterruptedException {
        if (!held.containsKey(fork)) {
            waitingFor = fork;
            RequestMessage request = newRequest(fork);
            transport.broadcast(request);
            while (!held.containsKey(fork)) {
                if (!tokenArrived.await(requestRetry.toMillis(), TimeUnit.MILLISECONDS)) {
                    log.info("[L={}] P{} still waiting for F{}, request resent", clock.get(), id, fork);
                    transport.broadcast(request); // même n°, même horodatage : pas une nouvelle demande
                }
            }
            waitingFor = NONE;
        }
        inUse.add(fork);
    }

    private RequestMessage newRequest(int fork) {
        long seq = ++requested[fork][id];
        long ts = clock.tick();
        requestTs[fork][id] = ts;
        log.info("[L={}] P{} requests F{} (seq {})", ts, id, fork, seq);
        return new RequestMessage(fork, id, seq, ts);
    }

    // interrompu en attente : on cède ce qu'on tenait déjà
    private void abandon() {
        waitingFor = NONE;
        inUse.clear();
        dispatchAll();
    }

    // --- côté réception (threads HTTP) ---

    public void onRequest(RequestMessage request) {
        checkFork(request.fork());
        checkPhilosopher(request.from());
        clock.onReceive(request.ts());
        lock.lock();
        try {
            int fork = request.fork();
            if (request.seq() > requested[fork][request.from()]) { // max : doublon ou retard ignorés
                requested[fork][request.from()] = request.seq();
                requestTs[fork][request.from()] = request.ts();
            }
            dispatch(fork);
        } finally {
            lock.unlock();
        }
    }

    public void onToken(TokenMessage message) {
        checkFork(message.fork());
        checkPhilosopher(message.from());
        if (message.served() == null || message.served().length != n || message.queue() == null) {
            throw new IllegalArgumentException("token F" + message.fork() + ": served must have " + n + " entries, queue must be set");
        }
        clock.onReceive(message.ts());
        lock.lock();
        try {
            int fork = message.fork();
            if (message.version() <= lastVersion[fork]) {
                log.info("P{} ignores duplicate of F{} (version {})", id, fork, message.version());
                return;
            }
            lastVersion[fork] = message.version();
            Token token = Token.from(message);
            // ma demande est servie : utilisée maintenant, ou abandonnée -> sinon le jeton reviendrait en boucle
            token.served[id] = Math.max(token.served[id], requested[fork][id]);
            held.put(fork, token);
            log.info("[L={}] P{} received F{} from P{} (version {})", clock.get(), id, fork, message.from(), message.version());
            if (waitingFor == fork) {
                inUse.add(fork); // réservé avant tout dispatch, la boucle se réveille ensuite
                tokenArrived.signalAll();
            }
            dispatch(fork);
        } finally {
            lock.unlock();
        }
    }

    // --- cession des jetons ---

    private void dispatchAll() {
        for (int fork : new ArrayList<>(held.keySet())) {
            dispatch(fork);
        }
    }

    // jeton présent et libre : au plus ancien demandeur, sinon on le garde
    private void dispatch(int fork) {
        Token token = held.get(fork);
        if (token == null || inUse.contains(fork)) {
            return;
        }
        mergeKnownRequests(token);
        token.queue.removeIf(p -> p.philosopherId() == id || p.seq() <= token.served[p.philosopherId()]);
        if (token.queue.isEmpty()) {
            return;
        }
        token.queue.sort(PendingRequest.OLDEST_FIRST);
        PendingRequest next = token.queue.remove(0);
        token.version++;
        held.remove(fork); // en transit : plus utilisable ici
        long ts = clock.tick();
        log.info("[L={}] P{} sends F{} to P{} (version {})", ts, id, fork, next.philosopherId(), token.version);
        transport.sendToken(next.philosopherId(), token.toMessage(id, ts));
    }

    // demandes connues ici mais pas encore dans la file du jeton
    private void mergeKnownRequests(Token token) {
        for (int j = 0; j < n; j++) {
            long seq = requested[token.fork][j];
            if (j == id || seq <= token.served[j]) {
                continue;
            }
            int philosopher = j;
            token.queue.removeIf(p -> p.philosopherId() == philosopher && p.seq() < seq);
            if (token.queue.stream().noneMatch(p -> p.philosopherId() == philosopher)) {
                token.queue.add(new PendingRequest(j, seq, requestTs[token.fork][j]));
            }
        }
    }

    private void checkFork(int fork) {
        if (!inRange(fork, n)) {
            throw new IllegalArgumentException("unknown fork " + fork);
        }
    }

    private void checkPhilosopher(int philosopher) {
        if (!inRange(philosopher, n)) {
            throw new IllegalArgumentException("unknown philosopher " + philosopher);
        }
    }

    private static boolean inRange(int value, int n) {
        return value >= 0 && value < n;
    }

    // observation (tests)
    boolean holds(int fork) {
        lock.lock();
        try {
            return held.containsKey(fork);
        } finally {
            lock.unlock();
        }
    }

    int[] pair() {
        return pair.clone();
    }

    // état mutable du jeton, uniquement sous verrou ; copié à l'envoi
    private static final class Token {
        final int fork;
        long version;
        final long[] served;
        final List<PendingRequest> queue;

        Token(int fork, long version, long[] served, List<PendingRequest> queue) {
            this.fork = fork;
            this.version = version;
            this.served = served;
            this.queue = queue;
        }

        static Token from(TokenMessage m) {
            return new Token(m.fork(), m.version(), m.served().clone(), new ArrayList<>(m.queue()));
        }

        TokenMessage toMessage(int from, long ts) {
            return new TokenMessage(fork, from, version, ts, served.clone(), List.copyOf(queue));
        }
    }
}
