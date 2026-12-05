package fr.philosophes.philosopher;

import fr.philosophes.philosopher.fork.ForkStrategy;
import fr.philosophes.philosopher.fork.token.PeerTransport;
import fr.philosophes.philosopher.fork.token.RequestMessage;
import fr.philosophes.philosopher.fork.token.TokenNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

// le profil token câble TokenNode ; réseau et moniteur mockés : aucun appel HTTP
@SpringBootTest(properties = {"philosopher.id=1", "token.peers=http://p0,http://p1,http://p2"})
@ActiveProfiles("token")
class TokenProfileTest {

    @MockitoBean
    private MonitorClient monitor;

    @MockitoBean
    private PeerTransport transport;

    @Autowired
    private ForkStrategy forks;

    @Test
    void tokenProfileUsesTheTokenNode() {
        assertThat(forks).isInstanceOf(TokenNode.class);
    }

    @Test
    void hungryPhilosopherRequestsTheTokenItLacks() {
        // P1 tient F1 ; paire (1, 2) -> demande F2 ; pense 1 à 3 s avant
        verify(transport, timeout(5_000).atLeastOnce())
                .broadcast(argThat((RequestMessage r) -> r.fork() == 2 && r.from() == 1));
    }
}
