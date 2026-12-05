package fr.philosophes.philosopher.fork.token;

import java.util.List;

// JETON envoyé à un seul philosophe
// version : +1 à chaque transfert -> doublon reconnu ; served[j] : dernière demande de Pj servie
public record TokenMessage(int fork, int from, long version, long ts, long[] served, List<PendingRequest> queue) {
}
