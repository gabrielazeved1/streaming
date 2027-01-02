package com.streaming.playback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import com.streaming.catalog.CatalogTestData;
import com.streaming.identity.JwtTestTokens;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PlaybackIntegrationTest {

    private static final String USER_TOKEN = JwtTestTokens.valid(2, "usuario@exemplo.com", "USER");
    private static final String ADMIN_TOKEN = JwtTestTokens.valid(1, "admin@exemplo.com", "ADMIN");
    private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    private CatalogTestData data;
    private ProgressTestData progress;

    @Autowired
    void setUp(JdbcTemplate jdbc) {
        data = new CatalogTestData(jdbc);
        progress = new ProgressTestData(jdbc);
    }

    @BeforeEach
    void clear() {
        progress.clear();
        data.clear();
    }

    @ParameterizedTest
    @ValueSource(strings = { "USER", "ADMIN" })
    void shouldReturnThePlaybackDataOfAReadyMovieWithVideo(String role) throws Exception {
        long id = data.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");

        playback(String.valueOf(id), tokenFor(role))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Big Buck Bunny"))
                .andExpect(jsonPath("$.hlsUrl").value("/videos/movies/" + id + "/master.m3u8"))
                .andExpect(jsonPath("$.durationSeconds").value(635));
    }

    @Test
    void shouldAnswerVideoNotAvailableForAReadyMovieWithoutVideo() throws Exception {
        long id = data.movie("Metropolis", "READY", BASE, "Drama");

        playback(String.valueOf(id), USER_TOKEN)
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Vídeo indisponível"))
                .andExpect(jsonPath("$.detail").value("Este filme ainda não tem vídeo."));
    }

    @ParameterizedTest
    @CsvSource({ "DRAFT,USER", "PROCESSING,USER", "FAILED,USER", "DRAFT,ADMIN", "PROCESSING,ADMIN", "FAILED,ADMIN" })
    void shouldHideMoviesThatAreNotReadyExactlyLikeTheDetails(String status, String role) throws Exception {
        long id = data.movieWithVideo("Indisponível", status, BASE, 60, "Drama");
        String token = tokenFor(role);

        JsonNode hidden = body(playback(String.valueOf(id), token).andExpect(status().isNotFound()));
        JsonNode missing = body(playback("999999", token).andExpect(status().isNotFound()));
        JsonNode detail = body(mvc.perform(get("/api/v1/movies/" + id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andExpect(status().isNotFound()));

        assertThat(withoutInstance(hidden)).isEqualTo(withoutInstance(missing)).isEqualTo(withoutInstance(detail));
        assertThat(hidden.get("title").asString()).isEqualTo("Filme não encontrado");
    }

    @Test
    void shouldRejectNonNumericId() throws Exception {
        playback("abc", USER_TOKEN)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Parâmetro inválido"))
                .andExpect(jsonPath("$.errors[0].field").value("id"));
    }

    @Test
    void shouldRequireAuthentication() throws Exception {
        long id = data.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");

        mvc.perform(get("/api/v1/movies/" + id + "/playback")).andExpect(status().isUnauthorized());
        playback(String.valueOf(id), JwtTestTokens.expired(2, "usuario@exemplo.com", "USER"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldStartFromTheBeginningWithoutProgress() throws Exception {
        long id = data.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");

        playback(String.valueOf(id), USER_TOKEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumePositionSeconds").value(0));
    }

    @Test
    void shouldResumeFromTheSavedPosition() throws Exception {
        long id = data.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");
        long ana = progress.user("Ana", "USER");
        progress.progress(ana, id, 212, false, BASE);

        playback(String.valueOf(id), JwtTestTokens.valid(ana, progress.email("Ana"), "USER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumePositionSeconds").value(212));
    }

    @ParameterizedTest
    @CsvSource({ "600, true", "0, false", "636, false" })
    void shouldStartFromTheBeginningWhenThereIsNothingToResume(int position, boolean completed) throws Exception {
        long id = data.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");
        long ana = progress.user("Ana", "USER");
        progress.progress(ana, id, position, completed, BASE);

        playback(String.valueOf(id), JwtTestTokens.valid(ana, progress.email("Ana"), "USER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumePositionSeconds").value(0));
    }

    @Test
    void shouldIgnoreTheProgressOfAnotherAccount() throws Exception {
        long id = data.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");
        long ana = progress.user("Ana", "USER");
        long bruno = progress.user("Bruno", "USER");
        progress.progress(bruno, id, 300, false, BASE);

        playback(String.valueOf(id), JwtTestTokens.valid(ana, progress.email("Ana"), "USER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumePositionSeconds").value(0));
    }

    @Nested
    @TestPropertySource(properties = "streaming.media.public-base-url=https://cdn.exemplo/")
    class WithConfiguredMediaBase {

        @Test
        void shouldBuildTheVideoAddressFromTheConfiguredBase() throws Exception {
            long id = data.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");

            playback(String.valueOf(id), USER_TOKEN)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.hlsUrl").value("https://cdn.exemplo/videos/movies/" + id + "/master.m3u8"));
        }
    }

    private ResultActions playback(String id, String token) throws Exception {
        return mvc.perform(get("/api/v1/movies/" + id + "/playback")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private static String tokenFor(String role) {
        return role.equals("ADMIN") ? ADMIN_TOKEN : USER_TOKEN;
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
