package fr.philosophes.philosopher;

import fr.philosophes.common.LamportClock;
import fr.philosophes.philosopher.fork.HttpPairSupervisorClient;
import fr.philosophes.philosopher.fork.HttpSupervisorClient;
import fr.philosophes.philosopher.fork.PairSupervisorClient;
import fr.philosophes.philosopher.fork.SupervisorClient;
import fr.philosophes.philosopher.fork.SupervisorProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** Beans techniques du philosophe. */
@Configuration // chaque @Bean = 1 objet créé une fois par Spring, injecté partout où son type est demandé
public class PhilosopherConfig {

    /**
     * Une seule horloge par philosophe. Bean partagé : à partir de la partie 3.3,
     * la réception de messages (onReceive) devra modifier la même horloge que la boucle.
     */
    @Bean
    LamportClock lamportClock() {
        return new LamportClock();
    }

    @Bean
    Sleeper sleeper() {
        return Sleeper.real();
    }

    @Bean // @Bean plutôt que @Component : construction avec timeouts
    MonitorClient monitorClient(PhilosopherProperties props) {
        return new HttpMonitorClient(HttpMonitorClient.createRestClient(
                props.monitorUrl(), props.monitorConnectTimeout(), props.monitorReadTimeout()));
    }

    @Bean
    @Profile("naive-supervisor") // inutile sans superviseur
    SupervisorClient supervisorClient(SupervisorProperties sup) {
        return new HttpSupervisorClient(HttpSupervisorClient.createRestClient(
                sup.url(), sup.connectTimeout(), sup.readTimeout()));
    }

    @Bean
    @Profile("pair-supervisor") // partie 3.1 / 3.2
    PairSupervisorClient pairSupervisorClient(SupervisorProperties sup) {
        return new HttpPairSupervisorClient(HttpSupervisorClient.createRestClient(
                sup.url(), sup.connectTimeout(), sup.readTimeout()));
    }
}
