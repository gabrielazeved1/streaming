package com.streaming.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.streaming.TestcontainersConfiguration;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LoginIntegrationTest {

    private static final String LOGIN = "/api/v1/auth/login";
    private static final String ME = "/api/v1/auth/me";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private long anaId;

    @BeforeEach
    void createAna() throws Exception {
        jdbc.update("delete from users");
        String body = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ana\",\"email\":\"ana@exemplo.com\",\"password\":\"segredo123\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        anaId = ((Number) JsonPath.read(body, "$.user.id")).longValue();
    }

    @Test
    void shouldLoginIgnoringEmailCase() throws Exception {
        login("ANA@exemplo.com", "segredo123")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("USER"));
    }

    @Test
    void shouldAnswerUnknownEmailAndWrongPasswordWithIdenticalBodies() throws Exception {
        String unknownEmail = login("ninguem@exemplo.com", "segredo123")
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Credenciais inválidas"))
                .andExpect(jsonPath("$.detail").value("E-mail ou senha inválidos."))
                .andReturn().getResponse().getContentAsString();
        String wrongPassword = login("ana@exemplo.com", "senha-errada")
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        assertThat(wrongPassword).isEqualTo(unknownEmail);
    }

    @Test
    void shouldRejectBlankEmail() throws Exception {
        login("", "segredo123")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("email"))
                .andExpect(jsonPath("$.errors[0].message").value("Informe seu e-mail."));
    }

    @Test
    void shouldReturnOwnDataWithoutPassword() throws Exception {
        String body = mvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, bearer(tokenOf("ana@exemplo.com"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(anaId))
                .andExpect(jsonPath("$.name").value("Ana"))
                .andExpect(jsonPath("$.email").value("ana@exemplo.com"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andReturn().getResponse().getContentAsString();

        Map<String, Object> fields = JsonPath.read(body, "$");
        assertThat(fields).containsOnlyKeys("id", "name", "email", "role");
    }

    @Test
    void shouldRejectMeWithoutToken() throws Exception {
        expectUnauthenticated(mvc.perform(get(ME)));
    }

    @Test
    void shouldRejectMeWithExpiredToken() throws Exception {
        expectUnauthenticated(mvc.perform(get(ME)
                .header(HttpHeaders.AUTHORIZATION, bearer(JwtTestTokens.expired(anaId, "ana@exemplo.com", "USER")))));
    }

    @Test
    void shouldRejectMeWhenTheAccountNoLongerExists() throws Exception {
        String token = tokenOf("ana@exemplo.com");
        jdbc.update("delete from users");

        expectUnauthenticated(mvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, bearer(token))));
    }

    @Test
    void shouldIgnoreExpiredTokenOnLoginAndRegister() throws Exception {
        String expired = bearer(JwtTestTokens.expired(anaId, "ana@exemplo.com", "USER"));

        mvc.perform(post(LOGIN).header(HttpHeaders.AUTHORIZATION, expired).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ana@exemplo.com\",\"password\":\"segredo123\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/auth/register").header(HttpHeaders.AUTHORIZATION, expired)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bia\",\"email\":\"bia@exemplo.com\",\"password\":\"segredo123\"}"))
                .andExpect(status().isCreated());
    }

    private String tokenOf(String email) throws Exception {
        String body = login(email, "segredo123").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static void expectUnauthenticated(ResultActions result) throws Exception {
        result.andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Não autenticado"))
                .andExpect(jsonPath("$.instance").value(ME));
    }
}
