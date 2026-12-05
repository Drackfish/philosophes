package fr.philosophes.philosopher.fork.token;

// DEMANDE diffusée à tous ; seq : n° de demande de "from" pour cette fourchette ; ts : Lamport
public record RequestMessage(int fork, int from, long seq, long ts) {
}
