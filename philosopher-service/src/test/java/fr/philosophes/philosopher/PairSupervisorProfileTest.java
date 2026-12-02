package fr.philosophes.philosopher;

import fr.philosophes.philosopher.fork.ForkStrategy;
import fr.philosophes.philosopher.fork.PairSupervisorClient;
import fr.philosophes.philosopher.fork.PairSupervisorForkStrategy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

// le profil pair-supervisor câble la bonne stratégie ; superviseur et moniteur mockés : aucun appel réseau
@SpringBootTest(properties = "philosopher.id=2")
@ActiveProfiles("pair-supervisor")
class PairSupervisorProfileTest {

    @MockitoBean
    private MonitorClient monitor;

    @MockitoBean
    private PairSupervisorClient supervisor; // répond false par défaut : la boucle réessaie

    @Autowired
    private ForkStrategy forks;

    @Test
    void pairSupervisorProfileUsesThePairStrategy() {
        assertThat(forks).isInstanceOf(PairSupervisorForkStrategy.class);
    }

    @Test
    void hungryPhilosopherAsksForItsPair() {
        // pense 1 à 3 s (valeurs par défaut) avant d'avoir faim
        verify(supervisor, timeout(5_000).atLeastOnce()).acquirePair(2);
    }
}
