package fr.philosophes.monitor;

import fr.philosophes.common.Event;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static fr.philosophes.common.EventType.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EventController.class) // couche web seule, sans Tomcat
class EventControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean // faux EventStore (mock Mockito)
    private EventStore store;

    private void postJson(String json, int expectedStatus) throws Exception {
        mvc.perform(post("/events").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is(expectedStatus));
    }

    @Test
    void postValidEventIsStoredAndReturns202() throws Exception {
        postJson("""
                {"philosopherId": 3, "type": "EATING", "lamport": 7, "wallClock": 1700000000000}
                """, 202);

        verify(store).add(new Event(3, EATING, 7, 1700000000000L));
    }

    @Test
    void negativePhilosopherIdIsRejectedWith400() throws Exception {
        postJson("""
                {"philosopherId": -1, "type": "EATING", "lamport": 7, "wallClock": 0}
                """, 400);
        verify(store, never()).add(any());
    }

    @Test
    void negativeLamportIsRejectedWith400() throws Exception {
        postJson("""
                {"philosopherId": 0, "type": "EATING", "lamport": -5, "wallClock": 0}
                """, 400);
        verify(store, never()).add(any());
    }

    @Test
    void unknownTypeIsRejectedWith400() throws Exception {
        postJson("""
                {"philosopherId": 0, "type": "SLEEPING", "lamport": 1, "wallClock": 0}
                """, 400);
        verify(store, never()).add(any());
    }

    @Test
    void missingTypeIsRejectedWith400() throws Exception {
        postJson("""
                {"philosopherId": 0, "lamport": 1, "wallClock": 0}
                """, 400);
        verify(store, never()).add(any());
    }

    @Test
    void malformedJsonIsRejectedWith400() throws Exception {
        postJson("{not json", 400);
        verify(store, never()).add(any());
    }

    @Test
    void getEventsReturnsTheStoreHistory() throws Exception {
        when(store.history()).thenReturn(List.of(
                new Event(0, HUNGRY, 1, 10),
                new Event(1, EATING, 2, 20)));

        mvc.perform(get("/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].philosopherId").value(0))
                .andExpect(jsonPath("$[0].type").value("HUNGRY"))
                .andExpect(jsonPath("$[1].lamport").value(2))
                .andExpect(jsonPath("$[1].type").value("EATING"));
    }

    @Test
    void getPhilosophersReturnsCurrentStates() throws Exception {
        when(store.currentStates()).thenReturn(List.of(new PhilosopherState(2, DONE, 9, 4)));

        mvc.perform(get("/philosophers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].philosopherId").value(2))
                .andExpect(jsonPath("$[0].state").value("DONE"))
                .andExpect(jsonPath("$[0].meals").value(4));
    }
}
