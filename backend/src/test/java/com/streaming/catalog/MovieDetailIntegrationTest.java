package com.streaming.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import com.streaming.identity.JwtTestTokens;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MovieDetailIntegrationTest {

    private static final String USER_TOKEN = JwtTestTokens.valid(2, "usuario@exemplo.com", "USER");
    private static final String ADMIN_TOKEN = JwtTestTokens.valid(1, "admin@exemplo.com", "ADMIN");
    private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    private CatalogTestData data;

    @Autowired
    void setUp(JdbcTemplate jdbc) {
        data = new CatalogTestData(jdbc);
    }

    @BeforeEach
    void clear() {
        data.clear();
    }

    @Test
    void shouldReturnAllDetailsOfAReadyMovie() throws Exception {
        long id = data.movie("Nosferatu", "READY", BASE, 1922, "14", 5400, "covers/3.jpg", "Terror", "Fantasia");

        detail(id, USER_TOKEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.title").value("Nosferatu"))
                .andExpect(jsonPath("$.synopsis").value("Sinopse de Nosferatu"))
                .andExpect(jsonPath("$.releaseYear").value(1922))
                .andExpect(jsonPath("$.ageRating").value("14"))
                .andExpect(jsonPath("$.durationSeconds").value(5400))
                .andExpect(jsonPath("$.genres[*].name", contains("Fantasia", "Terror")))
                .andExpect(jsonPath("$.coverUrl").value("/covers/3.jpg"));
    }

    @Test
    void shouldReturnNullDurationBeforeConversion() throws Exception {
        long id = data.movie("Metropolis", "READY", BASE, "Drama");

        detail(id, USER_TOKEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.durationSeconds").isEmpty());
    }

    @Test
    void shouldSayThatTheMovieHasVideoWithoutExposingThePath() throws Exception {
        long id = data.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");

        detail(id, USER_TOKEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasVideo").value(true))
                .andExpect(jsonPath("$.hlsPath").doesNotExist());
    }

    @Test
    void shouldSayThatTheMovieHasNoVideo() throws Exception {
        long id = data.movie("Metropolis", "READY", BASE, "Drama");

        detail(id, USER_TOKEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasVideo").value(false));
    }

    @Test
    void shouldAnswerNotFoundForMissingMovie() throws Exception {
        detail(999_999, USER_TOKEN)
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Filme não encontrado"))
                .andExpect(jsonPath("$.detail").value("O filme solicitado não existe ou não está disponível."));
    }

    @ParameterizedTest
    @CsvSource({ "DRAFT,USER", "PROCESSING,USER", "FAILED,USER", "DRAFT,ADMIN", "PROCESSING,ADMIN", "FAILED,ADMIN" })
    void shouldHideMoviesThatAreNotReadyExactlyLikeMissingOnes(String status, String role) throws Exception {
        long id = data.movie("Indisponível", status, BASE, "Drama");
        String token = role.equals("ADMIN") ? ADMIN_TOKEN : USER_TOKEN;

        JsonNode hidden = body(detail(id, token).andExpect(status().isNotFound()));
        JsonNode missing = body(detail(999_999, token).andExpect(status().isNotFound()));

        assertThat(withoutInstance(hidden)).isEqualTo(withoutInstance(missing));
    }

    @Test
    void shouldRejectNonNumericId() throws Exception {
        mvc.perform(get("/api/v1/movies/abc").header(HttpHeaders.AUTHORIZATION, "Bearer " + USER_TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Parâmetro inválido"))
                .andExpect(jsonPath("$.errors[0].field").value("id"))
                .andExpect(jsonPath("$.errors[0].message").value("Informe um número inteiro."));
    }

    @Test
    void shouldRequireAuthentication() throws Exception {
        long id = data.movie("Metropolis", "READY", BASE, "Drama");

        mvc.perform(get("/api/v1/movies/" + id)).andExpect(status().isUnauthorized());
    }

    private ResultActions detail(long id, String token) throws Exception {
        return mvc.perform(get("/api/v1/movies/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private static JsonNode withoutInstance(JsonNode problem) {
        ObjectNode copy = (ObjectNode) problem.deepCopy();
        copy.remove("instance");
        return copy;
    }
}
