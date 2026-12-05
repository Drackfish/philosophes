package fr.philosophes.philosopher.fork.token;

import fr.philosophes.common.LamportClock;
import fr.philosophes.philosopher.PhilosopherProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("token") // partie 3.3
public class TokenConfig {

    @Bean // close() appelé à l'arrêt (méthode inférée)
    PeerTransport peerTransport(PhilosopherProperties props, TokenProperties token) {
        token.pairOf(props.id()); // config incohérente -> échec au démarrage
        return HttpPeerTransport.create(props.id(), token.peers(), token.sendRetry(),
                token.connectTimeout(), token.readTimeout());
    }

    // même horloge que la boucle : EATING daté après la réception du jeton
    @Bean
    TokenNode tokenNode(PhilosopherProperties props, TokenProperties token, LamportClock clock, PeerTransport transport) {
        return new TokenNode(props.id(), token.peers().size(), token.pairOf(props.id()), clock, transport,
                token.requestRetry());
    }
}
