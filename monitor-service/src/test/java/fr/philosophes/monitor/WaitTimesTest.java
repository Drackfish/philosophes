package fr.philosophes.monitor;

import fr.philosophes.common.Event;
import org.junit.jupiter.api.Test;

import java.util.List;

import static fr.philosophes.common.EventType.DONE;
import static fr.philosophes.common.EventType.EATING;
import static fr.philosophes.common.EventType.HUNGRY;
import static fr.philosophes.common.EventType.THINKING;
import static org.assertj.core.api.Assertions.assertThat;

class WaitTimesTest {

    @Test
    void waitIsTheGapBetweenHungryAndTheNextEatingOfTheSamePhilosopher() {
        WaitTimes.Report r = WaitTimes.compute(List.of(
                new Event(0, THINKING, 1, 0),
                new Event(0, HUNGRY, 2, 1_000),
                new Event(1, HUNGRY, 2, 1_050),
                new Event(0, EATING, 3, 1_100), // P0 : 100 ms
                new Event(1, EATING, 4, 1_350), // P1 : 300 ms
                new Event(0, DONE, 4, 1_500),
                new Event(0, HUNGRY, 5, 2_000),
                new Event(0, EATING, 6, 2_300))); // P0 : 300 ms

        assertThat(r.philosophers()).containsExactly(
                new WaitTimes.Stats(0, 2, 200.0, 300),
                new WaitTimes.Stats(1, 1, 300.0, 300));
        assertThat(r.all()).isEqualTo(new WaitTimes.Stats(null, 3, 700.0 / 3, 300));
    }

    @Test
    void stillHungryOrEatingWithoutHungryIsNotCounted() {
        WaitTimes.Report r = WaitTimes.compute(List.of(
                new Event(0, EATING, 1, 500),    // HUNGRY jamais reçu
                new Event(1, HUNGRY, 1, 1_000))); // attend encore

        assertThat(r.philosophers()).isEmpty();
        assertThat(r.all()).isEqualTo(new WaitTimes.Stats(null, 0, 0.0, 0));
    }
}
