package fr.philosophes.philosopher.fork.token;

// envoi vers les autres philosophes ; appelé sous le verrou de TokenNode -> doit rendre la main tout de suite (asynchrone)
public interface PeerTransport extends AutoCloseable {

    // à tous sauf soi ; un seul essai, TokenNode renvoie la demande si le jeton ne vient pas
    void broadcast(RequestMessage request);

    // réessaie jusqu'à l'accusé de réception (2xx)
    void sendToken(int to, TokenMessage token);

    @Override
    void close();
}
