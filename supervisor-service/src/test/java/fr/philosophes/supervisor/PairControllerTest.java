package fr.philosophes.supervisor;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PairController.class)
@Import(ForkRegistry.class) // vrai registre, comme ForkControllerTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD) // registre neuf à chaque test
class PairControllerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void acquireReturns200WithBothForks() throws Exception {
        mvc.perform(post("/pairs/1/acquire"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.philosopherId").value(1))
                .andExpect(jsonPath("$.left.forkId").value(1))
                .andExpect(jsonPath("$.left.owner").value(1))
                .andExpect(jsonPath("$.right.forkId").value(2))
                .andExpect(jsonPath("$.right.owner").value(1));
    }

    @Test
    void lastPhilosopherGetsForkZero() throws Exception {
        mvc.perform(post("/pairs/4/acquire"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.left.forkId").value(4))
                .andExpect(jsonPath("$.right.forkId").value(0));
    }

    @Test
    void neighbourHoldingASharedForkGives409AndNothingIsReserved() throws Exception {
        mvc.perform(post("/pairs/1/acquire")).andExpect(status().isOk()); // F1, F2

        mvc.perform(post("/pairs/2/acquire")) // F2, F3
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.left.owner").value(1))
                .andExpect(jsonPath("$.right.free").value(true)); // F3 pas réservée : tout ou rien
    }

    @Test
    void releaseFreesBothForks() throws Exception {
        mvc.perform(post("/pairs/1/acquire")).andExpect(status().isOk());

        mvc.perform(post("/pairs/1/release"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.left.free").value(true))
                .andExpect(jsonPath("$.right.free").value(true));
        mvc.perform(post("/pairs/2/acquire")).andExpect(status().isOk());
    }

    @Test
    void releaseByAnotherPhilosopherFreesNothing() throws Exception {
        mvc.perform(post("/pairs/1/acquire")).andExpect(status().isOk()); // F1, F2

        mvc.perform(post("/pairs/0/release")) // P0 : F0, F1
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.right.owner").value(1)); // F1 toujours à P1
    }

    @Test
    void unknownPhilosopherReturns404() throws Exception {
        mvc.perform(post("/pairs/5/acquire")).andExpect(status().isNotFound());
        mvc.perform(post("/pairs/-1/release")).andExpect(status().isNotFound());
    }

    @Test
    void nonNumericPhilosopherReturns400() throws Exception {
        mvc.perform(post("/pairs/abc/acquire")).andExpect(status().isBadRequest());
    }
}
