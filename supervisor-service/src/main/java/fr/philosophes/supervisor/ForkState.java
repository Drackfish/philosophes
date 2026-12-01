package fr.philosophes.supervisor;

// owner null si libre
public record ForkState(int forkId, boolean free, Integer owner) {
}
