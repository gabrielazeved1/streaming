package com.streaming.catalog;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import com.streaming.identity.JwtTestTokens;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminMovieListIntegrationTest {

    private static final String ADMIN_TOKEN = JwtTestTokens.valid(1, "admin@exemplo.com", "ADMIN");
    private static final String USER_TOKEN = JwtTestTokens.valid(2, "usuario@exemplo.com", "USER");
    private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private CatalogTestData data;

    @BeforeEach
    void setUp() {
        data = new CatalogTestData(jdbc);
        data.clear();
    }

    private void oneMoviePerState() {
        data.movie("Rascunho", "DRAFT", BASE, "Drama");
        data.movie("Convertendo", "PROCESSING", BASE.plusSeconds(60), "Drama");
        data.movieWithVideo("Pronto", "READY", BASE.plusSeconds(120), 63, "Drama");
        long failed = data.movie("Falhou", "FAILED", BASE.plusSeconds(180), "Drama");
        jdbc.update("update movies set failure_message = 'A conversão falhou: x' where id = ?", failed);
    }

    private ResultActions list(String query, String token) throws Exception {
        var request = get("/api/v1/admin/movies" + query);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mvc.perform(request);
    }

    @Test
    void shouldListEveryStateNewestFirst() throws Exception {
        oneMoviePerState();

        list("", ADMIN_TOKEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.content[*].title", contains("Falhou", "Pronto", "Convertendo", "Rascunho")))
                .andExpect(jsonPath("$.content[*].status", contains("FAILED", "READY", "PROCESSING", "DRAFT")))
                .andExpect(jsonPath("$.content[0].failureMessage").value("A conversão falhou: x"))
                .andExpect(jsonPath("$.content[1].hasVideo").value(true))
                .andExpect(jsonPath("$.content[1].durationSeconds").value(63));
    }

    @Test
    void shouldBreakTiesByIdDescending() throws Exception {
        long first = data.movie("Primeiro", "DRAFT", BASE, "Drama");
        long second = data.movie("Segundo", "DRAFT", BASE, "Drama");

        list("", ADMIN_TOKEN).andExpect(jsonPath("$.content[*].id", contains((int) second, (int) first)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "PROCESSING", "READY", "FAILED"})
    void shouldFilterByStatus(String state) throws Exception {
        oneMoviePerState();

        list("?status=" + state, ADMIN_TOKEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].status").value(state));
    }

    @Test
    void shouldRejectUnknownStatus() throws Exception {
        list("?status=QUALQUER", ADMIN_TOKEN)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Parâmetro inválido"))
                .andExpect(jsonPath("$.errors[0].field").value("status"))
                .andExpect(jsonPath("$.errors[0].message").value("Use um destes valores: DRAFT, PROCESSING, READY, FAILED."));
    }

    @Test
    void shouldPaginate() throws Exception {
        oneMoviePerState();

        list("?size=2", ADMIN_TOKEN)
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void shouldReturnEmptyPageBeyondTheEnd() throws Exception {
        oneMoviePerState();

        list("?page=5", ADMIN_TOKEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(4));
    }

    @Test
    void shouldRejectNegativePage() throws Exception {
        list("?page=-1", ADMIN_TOKEN)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("page"));
    }

    @Test
    void shouldRejectZeroSize() throws Exception {
        list("?size=0", ADMIN_TOKEN)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("size"));
    }

    @Test
    void shouldCapPageSizeAt100() throws Exception {
        list("?size=500", ADMIN_TOKEN).andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void shouldRequireToken() throws Exception {
        list("", null).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldForbidUserRole() throws Exception {
        list("", USER_TOKEN).andExpect(status().isForbidden());
    }
}
