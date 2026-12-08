package fr.philosophes.philosopher;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * Démarre la boucle du philosophe dans un thread dédié quand le contexte Spring est prêt,
 * et l'arrête proprement à la fermeture de l'application.
 *
 * Thread dédié : la boucle est infinie, elle ne doit bloquer ni le démarrage de Spring
 * ni les threads de Tomcat.
 */
@Component
public class PhilosopherRunner implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(PhilosopherRunner.class);
    private static final long STOP_TIMEOUT_MS = 5_000;

    private final PhilosopherLoop loop;
    private final int philosopherId;

    // volatile : écrit par le thread de Spring (start/stop), lu par d'autres threads
    private volatile Thread thread;

    // loop injectée : même instance singleton que celle créée par Spring
    public PhilosopherRunner(PhilosopherLoop loop, PhilosopherProperties props) {
        this.loop = loop;
        this.philosopherId = props.id();
    }

    @Override
    public void start() {
        Thread t = new Thread(() -> runLoop(), "philosopher-" + philosopherId);
        thread = t;
        t.start();
    }

    private void runLoop() {
        log.info("Philosopher {} starts", philosopherId);
        try {
            loop.run();
        } catch (InterruptedException e) {
            // arrêt demandé par stop() : sortie normale
            log.info("Philosopher {} stopped", philosopherId);
        } catch (RuntimeException e) {
            log.error("Philosopher {} crashed", philosopherId, e);
        }
    }

    /** Interrompt le thread puis attend sa fin (borné, pour ne pas bloquer l'arrêt de l'application). */
    @Override
    public void stop() {
        Thread t = thread;
        if (t == null) {
            return;
        }
        t.interrupt();
        try {
            t.join(STOP_TIMEOUT_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // on ne perd pas l'interruption du thread appelant
        }
        if (t.isAlive()) {
            log.warn("Philosopher {} did not stop within {} ms", philosopherId, STOP_TIMEOUT_MS);
        }
    }

    @Override
    public boolean isRunning() {
        Thread t = thread;
        return t != null && t.isAlive();
    }
}
