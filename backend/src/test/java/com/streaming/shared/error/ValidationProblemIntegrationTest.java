package com.streaming.shared.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser
@Import({TestcontainersConfiguration.class, ValidationProblemIntegrationTest.EchoController.class})
class ValidationProblemIntegrationTest {

    private static final String ECHO = "/api/v1/teste/eco";

    @Autowired
    private MockMvc mvc;

    @Test
    void shouldListFieldErrorsInPortuguese() throws Exception {
        expectProblem(postJson("{}"), 400, "Dados inválidos")
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.errors[0].message").value("Informe seu nome."));
    }

    @Test
    void shouldExplainMalformedJson() throws Exception {
        expectProblem(postJson("{\"name\":"), 400, "Corpo da requisição inválido");
    }

    @Test
    void shouldExplainUnsupportedMediaType() throws Exception {
        expectProblem(mvc.perform(post(ECHO).contentType(MediaType.APPLICATION_FORM_URLENCODED).content("name=Ana")),
                415, "Formato não suportado");
    }

    @Test
    void shouldExplainMethodNotAllowed() throws Exception {
        expectProblem(mvc.perform(get(ECHO)), 405, "Método não permitido");
    }

    private ResultActions postJson(String body) throws Exception {
        return mvc.perform(post(ECHO).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static ResultActions expectProblem(ResultActions result, int status, String title) throws Exception {
        return result.andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value(title))
                .andExpect(jsonPath("$.instance").value(ECHO));
    }

    record EchoRequest(@NotBlank(message = "Informe seu nome.") String name) {
    }

    @RestController
    static class EchoController {

        @PostMapping(ECHO)
        EchoRequest echo(@Valid @RequestBody EchoRequest request) {
            return request;
        }
    }
}
