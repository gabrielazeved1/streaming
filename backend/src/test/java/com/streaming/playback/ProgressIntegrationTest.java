package com.streaming.playback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import com.streaming.catalog.CatalogTestData;
import com.streaming.identity.JwtTestTokens;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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
class ProgressIntegrationTest {

    private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    private CatalogTestData catalog;
    private ProgressTestData progress;
    private long userId;
    private String userToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        catalog = new CatalogTestData(jdbc);
        progress = new ProgressTestData(jdbc);
        progress.clear();
        catalog.clear();
        userId = progress.user("Ana", "USER");
        userToken = JwtTestTokens.valid(userId, progress.email("Ana"), "USER");
        long adminId = progress.user("Admin", "ADMIN");
        adminToken = JwtTestTokens.valid(adminId, progress.email("Admin"), "ADMIN");
    }

    @Test
    void shouldSaveThePositionOfAMovieWithVideo() throws Exception {
        long movie = catalog.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");
        Instant before = Instant.now();

        save(movie, "{\"positionSeconds\":212}", userToken).andExpect(status().isNoContent());

        Map<String, Object> row = progress.progressRow(userId, movie);
        assertThat(row.get("position_seconds")).isEqualTo(212);
        assertThat(row.get("completed")).isEqualTo(false);
        assertThat(((Timestamp) row.get("updated_at")).toInstant())
                .isBetween(before.minus(Duration.ofSeconds(5)), Instant.now().plus(Duration.ofSeconds(5)));
    }

    @Test
    void shouldGiveTheSameResultWhenTheSamePositionIsSavedTwice() throws Exception {
        long movie = catalog.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");

        save(movie, "{\"positionSeconds\":212}", userToken).andExpect(status().isNoContent());
        save(movie, "{\"positionSeconds\":212}", userToken).andExpect(status().isNoContent());

        assertThat(progress.progressCount()).isEqualTo(1);
        assertThat(progress.progressRow(userId, movie).get("position_seconds")).isEqualTo(212);
    }

    @Test
    void shouldReplaceThePreviousPosition() throws Exception {
        long movie = catalog.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");

        save(movie, "{\"positionSeconds\":212}", userToken).andExpect(status().isNoContent());
        save(movie, "{\"positionSeconds\":300}", userToken).andExpect(status().isNoContent());

        assertThat(progress.progressCount()).isEqualTo(1);
        assertThat(progress.progressRow(userId, movie).get("position_seconds")).isEqualTo(300);
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 100 })
    void shouldAcceptTheLimitsOfTheMovie(int position) throws Exception {
        long movie = catalog.movieWithVideo("Curta", "READY", BASE, 100, "Animação");

        save(movie, "{\"positionSeconds\":" + position + "}", userToken).andExpect(status().isNoContent());

        assertThat(progress.progressRow(userId, movie).get("position_seconds")).isEqualTo(position);
    }

    @ParameterizedTest
    @ValueSource(ints = { -1, 101 })
    void shouldRejectAPositionOutsideTheMovieAndKeepThePreviousOne(int position) throws Exception {
        long movie = catalog.movieWithVideo("Curta", "READY", BASE, 100, "Animação");
        save(movie, "{\"positionSeconds\":40}", userToken).andExpect(status().isNoContent());

        save(movie, "{\"positionSeconds\":" + position + "}", userToken)
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Posição inválida"))
                .andExpect(jsonPath("$.detail").value("A posição precisa estar entre 0 e a duração do filme."))
                .andExpect(jsonPath("$.instance").value("/api/v1/progress/" + movie));

        assertThat(progress.progressRow(userId, movie).get("position_seconds")).isEqualTo(40);
    }

    @Test
    void shouldCompleteFromNinetyFivePercentAndReopenWhenWatchedAgain() throws Exception {
        long movie = catalog.movieWithVideo("Curta", "READY", BASE, 100, "Animação");

        save(movie, "{\"positionSeconds\":94}", userToken).andExpect(status().isNoContent());
        assertThat(progress.progressRow(userId, movie).get("completed")).isEqualTo(false);

        save(movie, "{\"positionSeconds\":95}", userToken).andExpect(status().isNoContent());
        assertThat(progress.progressRow(userId, movie).get("completed")).isEqualTo(true);

        save(movie, "{\"positionSeconds\":10}", userToken).andExpect(status().isNoContent());
        assertThat(progress.progressRow(userId, movie).get("completed")).isEqualTo(false);
    }

    @Test
    void shouldRoundAFractionalPositionDown() throws Exception {
        long movie = catalog.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");

        save(movie, "{\"positionSeconds\":212.8}", userToken).andExpect(status().isNoContent());

        assertThat(progress.progressRow(userId, movie).get("position_seconds")).isEqualTo(212);
    }

    @Test
    void shouldRejectNonNumericMovieId() throws Exception {
        mvc.perform(put("/api/v1/progress/abc").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"positionSeconds\":10}").header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Parâmetro inválido"))
                .andExpect(jsonPath("$.errors[0].field").value("movieId"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "{}", "{\"positionSeconds\":null}" })
    void shouldRequireThePosition(String body) throws Exception {
        long movie = catalog.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");

        save(movie, body, userToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Dados inválidos"))
                .andExpect(jsonPath("$.errors[0].field").value("positionSeconds"))
                .andExpect(jsonPath("$.errors[0].message").value("Informe a posição."));
    }

    @Test
    void shouldRejectAPositionThatIsNotANumber() throws Exception {
        long movie = catalog.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");

        save(movie, "{\"positionSeconds\":\"abc\"}", userToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Corpo da requisição inválido"));
        assertThat(progress.progressCount()).isZero();
    }

    @ParameterizedTest
    @CsvSource({ "DRAFT,USER", "PROCESSING,USER", "FAILED,USER", "DRAFT,ADMIN", "PROCESSING,ADMIN", "FAILED,ADMIN" })
    void shouldHideMoviesThatAreNotReadyExactlyLikeTheDetails(String status, String role) throws Exception {
        long movie = catalog.movieWithVideo("Indisponível", status, BASE, 60, "Drama");
        String token = role.equals("ADMIN") ? adminToken : userToken;

        JsonNode hidden = body(save(movie, "{\"positionSeconds\":10}", token).andExpect(status().isNotFound()));
        JsonNode missing = body(save(999999, "{\"positionSeconds\":10}", token).andExpect(status().isNotFound()));
        JsonNode detail = body(mvc.perform(get("/api/v1/movies/" + movie)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andExpect(status().isNotFound()));

        assertThat(withoutInstance(hidden)).isEqualTo(withoutInstance(missing)).isEqualTo(withoutInstance(detail));
        assertThat(hidden.get("title").asString()).isEqualTo("Filme não encontrado");
        assertThat(progress.progressCount()).isZero();
    }

    @Test
    void shouldAnswerVideoNotAvailableForAReadyMovieWithoutVideo() throws Exception {
        long movie = catalog.movie("Metropolis", "READY", BASE, "Drama");

        save(movie, "{\"positionSeconds\":10}", userToken)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Vídeo indisponível"))
                .andExpect(jsonPath("$.detail").value("Este filme ainda não tem vídeo."));
    }

    @Test
    void shouldRequireAuthentication() throws Exception {
        long movie = catalog.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");

        mvc.perform(put("/api/v1/progress/" + movie).contentType(MediaType.APPLICATION_JSON)
                .content("{\"positionSeconds\":10}")).andExpect(status().isUnauthorized());
        save(movie, "{\"positionSeconds\":10}", JwtTestTokens.expired(userId, progress.email("Ana"), "USER"))
                .andExpect(status().isUnauthorized());
        assertThat(progress.progressCount()).isZero();
    }

    @Test
    void shouldKeepTheProgressOfEachAccountApart() throws Exception {
        long movie = catalog.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");
        long brunoId = progress.user("Bruno", "USER");
        String brunoToken = JwtTestTokens.valid(brunoId, progress.email("Bruno"), "USER");

        save(movie, "{\"positionSeconds\":100}", userToken).andExpect(status().isNoContent());
        save(movie, "{\"positionSeconds\":300}", brunoToken).andExpect(status().isNoContent());

        assertThat(progress.progressRow(userId, movie).get("position_seconds")).isEqualTo(100);
        assertThat(progress.progressRow(brunoId, movie).get("position_seconds")).isEqualTo(300);
    }

    private ResultActions save(long movieId, String body, String token) throws Exception {
        return mvc.perform(put("/api/v1/progress/" + movieId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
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
