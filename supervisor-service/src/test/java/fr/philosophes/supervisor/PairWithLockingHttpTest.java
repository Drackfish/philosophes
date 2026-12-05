package fr.philosophes.supervisor;

import org.junit.jupiter.api.RepeatedTest;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// 3.2 : même scénario que PairWithoutLockingHttpTest, verrou activé ; le délai garde la fenêtre de course ouverte
// 20 répétitions (HTTP plus lent) ; les 100 répétitions sont dans ForkRegistryConcurrencyTest
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"forks.locking=true", "forks.check-to-write-delay-ms=20"})
class PairWithLockingHttpTest extends PairHttpConcurrencySupport {

    @RepeatedTest(20)
    void noForkIsEverGrantedTwice() throws Exception {
        List<Integer> granted = requestAllPairsAtOnce();

        assertThat(maxClaimsOnAFork(granted)).isLessThanOrEqualTo(1); // sûreté
        assertThat(granted).isNotEmpty();                             // vivacité
    }
}
