package fr.philosophes.philosopher.fork.token;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TokenController.class)
@ActiveProfiles("token")
class TokenControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private TokenNode node;

    @Test
    void requestIsPassedToTheNode() throws Exception {
        mvc.perform(post("/token/requests").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fork\":2,\"from\":1,\"seq\":3,\"ts\":17}"))
                .andExpect(status().isAccepted());

        verify(node).onRequest(new RequestMessage(2, 1, 3, 17));
    }

    @Test
    void tokenIsAcknowledgedWith200() throws Exception {
        mvc.perform(post("/token/tokens").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fork\":2,\"from\":2,\"version\":1,\"ts\":5,\"served\":[0,0,0,0,0],"
                                + "\"queue\":[{\"philosopherId\":3,\"seq\":1,\"ts\":4}]}"))
                .andExpect(status().isOk());

        verify(node).onToken(any(TokenMessage.class));
    }

    @Test
    void invalidMessageGives400() throws Exception {
        doThrow(new IllegalArgumentException("unknown fork 9")).when(node).onRequest(any());

        mvc.perform(post("/token/requests").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fork\":9,\"from\":1,\"seq\":1,\"ts\":1}"))
                .andExpect(status().isBadRequest());
    }
}
