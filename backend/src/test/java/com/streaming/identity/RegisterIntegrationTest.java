package com.streaming.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.streaming.TestcontainersConfiguration;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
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
@ExtendWith(OutputCaptureExtension.class)
class RegisterIntegrationTest {

    private static final String REGISTER = "/api/v1/auth/register";
    private static final String MARKER_PASSWORD = "Marcador-Senha-123";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void cleanUsers() {
        jdbc.update("delete from users");
    }

    @Test
    void shouldCreateUserAndReturnUsableToken() throws Exception {
        String body = register("{\"name\":\"Ana\",\"email\":\"ana@exemplo.com\",\"password\":\"segredo123\","
                + "\"role\":\"ADMIN\"}")
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/v1/auth/me"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.name").value("Ana"))
                .andExpect(jsonPath("$.user.email").value("ana@exemplo.com"))
                .andExpect(jsonPath("$.user.role").value("USER"))
                .andReturn().getResponse().getContentAsString();

        Instant expiresAt = Instant.parse(JsonPath.read(body, "$.expiresAt"));
        assertThat(Duration.between(Instant.now(), expiresAt)).isBetween(Duration.ofMinutes(239), Duration.ofHours(4));

        String token = JsonPath.read(body, "$.accessToken");
        mvc.perform(get("/api/v1/qualquer").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldRejectBlankName() throws Exception {
        expectFieldError(registerWith("", "ana@exemplo.com", "segredo123"), "name", "Informe seu nome.");
    }

    @Test
    void shouldRejectNameLongerThan100() throws Exception {
        expectFieldError(registerWith("a".repeat(101), "ana@exemplo.com", "segredo123"), "name",
                "O nome pode ter no máximo 100 caracteres.");
    }

    @Test
    void shouldRejectInvalidEmail() throws Exception {
        expectFieldError(registerWith("Ana", "ana", "segredo123"), "email", "Informe um e-mail válido.");
    }

    @Test
    void shouldRejectShortPassword() throws Exception {
        expectFieldError(registerWith("Ana", "ana@exemplo.com", "1234567"), "password",
                "A senha precisa ter pelo menos 8 caracteres.");
    }

    // 37 letras acentuadas ocupam 74 bytes, acima do limite do bcrypt
    @Test
    void shouldRejectPasswordLongerThan72Bytes() throws Exception {
        expectFieldError(registerWith("Ana", "ana@exemplo.com", "é".repeat(37)), "password",
                "A senha pode ter no máximo 72 bytes (letras acentuadas contam como 2).");
    }

    @Test
    void shouldAcceptPasswordOfExactly72Bytes() throws Exception {
        registerWith("Ana", "ana@exemplo.com", "é".repeat(36)).andExpect(status().isCreated());
    }

    @Test
    void shouldRejectEmailAlreadyRegisteredIgnoringCaseAndSpaces() throws Exception {
        registerWith("Ana", "ana@exemplo.com", "segredo123").andExpect(status().isCreated());

        registerWith("Outra", "  ANA@Exemplo.com ", "segredo123")
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("E-mail já cadastrado"))
                .andExpect(jsonPath("$.detail").value("Este e-mail já está cadastrado."))
                .andExpect(jsonPath("$.instance").value(REGISTER));
    }

    @Test
    void shouldNeverLogOrReturnThePassword(CapturedOutput output) throws Exception {
        String created = registerWith("Ana", "ana@exemplo.com", MARKER_PASSWORD)
                .andReturn().getResponse().getContentAsString();
        String conflict = registerWith("Ana", "ana@exemplo.com", MARKER_PASSWORD)
                .andReturn().getResponse().getContentAsString();

        assertThat(created).doesNotContain(MARKER_PASSWORD);
        assertThat(conflict).doesNotContain(MARKER_PASSWORD);
        assertThat(output.getAll()).doesNotContain(MARKER_PASSWORD);
    }

    private ResultActions registerWith(String name, String email, String password) throws Exception {
        return register("{\"name\":\"%s\",\"email\":\"%s\",\"password\":\"%s\"}".formatted(name, email, password));
    }

    private ResultActions register(String json) throws Exception {
        return mvc.perform(post(REGISTER).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static void expectFieldError(ResultActions result, String field, String message) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Dados inválidos"))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value(field))
                .andExpect(jsonPath("$.errors[0].message").value(message));
    }
}
