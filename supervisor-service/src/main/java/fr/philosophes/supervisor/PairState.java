package fr.philosophes.supervisor;

// réponse des endpoints /pairs : la paire du philosophe et qui tient chacune des deux fourchettes
public record PairState(int philosopherId, ForkState left, ForkState right) {
}
