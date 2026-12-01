package fr.philosophes.philosopher.fork;

import java.util.Arrays;

// faux superviseur : même règles naïves (isFree et acquire séparés, release sans contrôle)
// méthodes synchronized : isole la faille testée (interblocage, famine) de la course déjà prouvée côté superviseur
class InMemorySupervisor implements SupervisorClient {

    static final int FREE = -1;

    private final int[] owners;

    InMemorySupervisor(int forkCount) {
        owners = new int[forkCount];
        Arrays.fill(owners, FREE);
    }

    @Override
    public synchronized boolean isFree(int forkId) {
        return owners[forkId] == FREE;
    }

    @Override
    public synchronized boolean acquire(int forkId, int philosopherId) {
        if (owners[forkId] != FREE) {
            return false; // 409
        }
        owners[forkId] = philosopherId;
        return true;
    }

    @Override
    public synchronized void release(int forkId) {
        owners[forkId] = FREE;
    }

    synchronized int owner(int forkId) {
        return owners[forkId];
    }

    synchronized int[] owners() {
        return owners.clone();
    }
}
