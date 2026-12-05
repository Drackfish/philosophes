package fr.philosophes.philosopher.fork.token;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenPropertiesTest {

    private static final List<String> FIVE_PEERS = List.of("http://p0", "http://p1", "http://p2", "http://p3", "http://p4");
    private static final Duration D = Duration.ofMillis(100);

    private static TokenProperties props(List<String> peers, List<Integer> forks) {
        return new TokenProperties(peers, forks, D, D, D, D);
    }

    @Test
    void defaultRuleGivesNeighbourPairSorted() {
        TokenProperties p = props(FIVE_PEERS, null);

        assertThat(p.pairOf(1)).containsExactly(1, 2);
        assertThat(p.pairOf(4)).containsExactly(0, 4);
    }

    @Test
    void anyPairCanBeConfigured() {
        assertThat(props(FIVE_PEERS, List.of(3, 1)).pairOf(0)).containsExactly(1, 3);
    }

    @Test
    void missingPeersAreAllowedOutsideTheTokenProfileButNotForAPair() {
        TokenProperties p = props(null, null);

        assertThat(p.peers()).isEmpty();
        assertThatThrownBy(() -> p.pairOf(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void inconsistentConfigurationIsRejected() {
        assertThatThrownBy(() -> props(FIVE_PEERS, null).pairOf(5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> props(FIVE_PEERS, List.of(2, 2)).pairOf(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> props(FIVE_PEERS, List.of(1, 5)).pairOf(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> props(FIVE_PEERS, List.of(1)).pairOf(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TokenProperties(FIVE_PEERS, null, Duration.ZERO, D, D, D))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
