package fr.philosophes.philosopher;

import fr.philosophes.common.LamportClock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Beans techniques du philosophe. */
@Configuration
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

    @Bean
    MonitorClient monitorClient(PhilosopherProperties props) {
        return new HttpMonitorClient(HttpMonitorClient.createRestClient(
                props.monitorUrl(), props.monitorConnectTimeout(), props.monitorReadTimeout()));
    }
}
