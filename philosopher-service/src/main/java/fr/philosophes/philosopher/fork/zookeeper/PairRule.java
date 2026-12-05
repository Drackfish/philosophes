package fr.philosophes.philosopher.fork.zookeeper;

// zookeeper.pair-rule : least-requested (défaut) ou neighbour (mêmes paires que la 3.3, pour comparer)
public enum PairRule {

    LEAST_REQUESTED,
    NEIGHBOUR
}
