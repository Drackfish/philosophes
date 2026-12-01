package fr.philosophes.philosopher.fork;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Partie 1 : philosophes gâtés. Chacun a ses propres fourchettes, rien n'est partagé :
 * acquérir ne bloque jamais et libérer ne fait rien.
 */
@Component
@Profile("spoiled") // bean seulement si profil actif → une seule ForkStrategy à injecter
public class SpoiledForkStrategy implements ForkStrategy {

    @Override
    public void acquire() {
        // rien à attendre : les fourchettes sont toujours disponibles
    }

    @Override
    public void release() {
        // rien à rendre
    }
}
