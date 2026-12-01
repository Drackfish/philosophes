package fr.philosophes.philosopher;

import fr.philosophes.common.Event;
import fr.philosophes.philosopher.fork.ForkStrategy;
import fr.philosophes.philosopher.fork.SpoiledForkStrategy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static fr.philosophes.common.EventType.THINKING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/**
 * Test d'intégration : le contexte Spring complet démarre avec la configuration par défaut
 * (profil spoiled) et le runner lance la boucle tout seul.
 * Le MonitorClient est remplacé par un mock : le test n'envoie rien sur le réseau.
 */
@SpringBootTest(properties = "philosopher.id=7")
class PhilosopherApplicationTest {

    @MockitoBean
    private MonitorClient monitor;

    @Autowired
    private ForkStrategy forks;

    @Autowired
    private PhilosopherRunner runner;

    @Test
    void spoiledProfileIsActiveByDefault() {
        assertThat(forks).isInstanceOf(SpoiledForkStrategy.class);
    }

    @Test
    void loopStartsWithTheContextAndEmitsThinking() {
        assertThat(runner.isRunning()).isTrue();
        verify(monitor, timeout(2_000)).send(argThat((Event e) ->
                e.type() == THINKING && e.philosopherId() == 7 && e.lamport() == 1));
    }
}
