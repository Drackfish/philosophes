package fr.philosophes.monitor;

import fr.philosophes.common.Event;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static fr.philosophes.common.EventType.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(DashboardController.class) // couche web seule, sans Tomcat
class DashboardControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean // faux EventStore (mock Mockito)
    private EventStore store;

    @Test
    void emptyDashboardRenders() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard"))
                .andExpect(content().string(containsString("Aucun philosophe")))
                .andExpect(content().string(containsString("http-equiv=\"refresh\" content=\"1\"")));
    }

    @Test
    void dashboardShowsStatesAndMostRecentEventFirst() throws Exception {
        when(store.currentStates()).thenReturn(List.of(new PhilosopherState(4, EATING, 12, 3)));
        when(store.recentHistory(DashboardController.HISTORY_SIZE)).thenReturn(List.of(
                new Event(4, HUNGRY, 11, 0),
                new Event(4, EATING, 12, 0)));

        MvcResult result = mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("philosophers", List.of(new PhilosopherState(4, EATING, 12, 3))))
                .andExpect(content().string(containsString("P4")))
                .andReturn();

        // records : pas de getters JavaBean -> lecture du modèle + AssertJ
        @SuppressWarnings("unchecked")
        List<DashboardController.HistoryRow> history =
                (List<DashboardController.HistoryRow>) result.getModelAndView().getModel().get("history");
        assertThat(history).extracting(row -> row.lamport()).containsExactly(12L, 11L);
    }
}
