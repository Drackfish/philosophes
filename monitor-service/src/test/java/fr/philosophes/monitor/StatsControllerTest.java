package fr.philosophes.monitor;

import fr.philosophes.common.Event;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static fr.philosophes.common.EventType.EATING;
import static fr.philosophes.common.EventType.HUNGRY;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StatsController.class)
class StatsControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private EventStore store;

    @Test
    void waitStatsAreServedAsJson() throws Exception {
        when(store.history()).thenReturn(List.of(new Event(2, HUNGRY, 1, 1_000), new Event(2, EATING, 2, 1_250)));

        mvc.perform(get("/stats/waits"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.philosophers[0].philosopherId").value(2))
                .andExpect(jsonPath("$.philosophers[0].meals").value(1))
                .andExpect(jsonPath("$.philosophers[0].maxMs").value(250))
                .andExpect(jsonPath("$.all.averageMs").value(250.0));
    }
}
