package fr.philosophes.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class EventTest {

    @Test
    void exposesItsComponents() {
        Event event = new Event(3, EventType.EATING, 42, 1_700_000_000_000L);

        assertEquals(3, event.philosopherId());
        assertEquals(EventType.EATING, event.type());
        assertEquals(42, event.lamport());
        assertEquals(1_700_000_000_000L, event.wallClock());
    }

    @Test
    void recordsWithSameValuesAreEqual() {
        Event a = new Event(1, EventType.HUNGRY, 5, 1000);
        Event b = new Event(1, EventType.HUNGRY, 5, 1000);

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    void rejectsNullType() {
        assertThrows(NullPointerException.class, () -> new Event(0, null, 0, 0));
    }

    @Test
    void rejectsNegativeLamport() {
        assertThrows(IllegalArgumentException.class, () -> new Event(0, EventType.DONE, -1, 0));
    }

    @Test
    void rejectsNegativePhilosopherId() {
        assertThrows(IllegalArgumentException.class, () -> new Event(-1, EventType.DONE, 0, 0));
    }
}
