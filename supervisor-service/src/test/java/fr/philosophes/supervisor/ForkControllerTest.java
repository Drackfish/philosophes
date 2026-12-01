package fr.philosophes.supervisor;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ForkController.class)
@Import(ForkRegistry.class) // vrai registre : état simple, pas besoin de mock
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD) // registre neuf à chaque test
class ForkControllerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void freeForkIsReportedFree() throws Exception {
        mvc.perform(get("/forks/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.forkId").value(1))
                .andExpect(jsonPath("$.free").value(true))
                .andExpect(jsonPath("$.owner").isEmpty());
    }

    @Test
    void acquireReturns200WithTheOwner() throws Exception {
        mvc.perform(post("/forks/1/acquire").param("philosopherId", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.free").value(false))
                .andExpect(jsonPath("$.owner").value(3));
    }

    @Test
    void busyForkReturns409() throws Exception {
        mvc.perform(post("/forks/1/acquire").param("philosopherId", "3")).andExpect(status().isOk());

        mvc.perform(post("/forks/1/acquire").param("philosopherId", "4"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.owner").value(3));
    }

    @Test
    void releaseFreesTheFork() throws Exception {
        mvc.perform(post("/forks/1/acquire").param("philosopherId", "3")).andExpect(status().isOk());

        mvc.perform(post("/forks/1/release"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.free").value(true));
    }

    @Test
    void unknownForkReturns404() throws Exception {
        mvc.perform(get("/forks/5")).andExpect(status().isNotFound());
        mvc.perform(post("/forks/-1/acquire").param("philosopherId", "0")).andExpect(status().isNotFound());
        mvc.perform(post("/forks/9/release")).andExpect(status().isNotFound());
    }

    @Test
    void invalidPhilosopherIdReturns400() throws Exception {
        mvc.perform(post("/forks/1/acquire").param("philosopherId", "-2")).andExpect(status().isBadRequest());
        mvc.perform(post("/forks/1/acquire").param("philosopherId", "abc")).andExpect(status().isBadRequest());
        mvc.perform(post("/forks/1/acquire")).andExpect(status().isBadRequest());
    }
}
