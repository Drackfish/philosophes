package fr.philosophes.supervisor;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// 3.1 : ce test PASSE quand la faille se produit (démonstration à travers les threads Tomcat)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"forks.locking=false", "forks.check-to-write-delay-ms=200"})
class PairWithoutLockingHttpTest extends PairHttpConcurrencySupport {

    @Test
    void aForkIsGrantedToTwoPhilosophers() throws Exception {
        List<Integer> granted = requestAllPairsAtOnce();

        // sûreté violée : au moins une fourchette appartient à deux paires accordées
        assertThat(maxClaimsOnAFork(granted)).isGreaterThan(1);
    }
}
