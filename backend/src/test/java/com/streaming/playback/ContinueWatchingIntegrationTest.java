package com.streaming.playback;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import com.streaming.catalog.CatalogTestData;
import com.streaming.identity.JwtTestTokens;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ContinueWatchingIntegrationTest {

    private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private CatalogTestData catalog;
    private ProgressTestData progress;
    private long ana;
    private String anaToken;

    @BeforeEach
    void setUp() {
        catalog = new CatalogTestData(jdbc);
        progress = new ProgressTestData(jdbc);
        progress.clear();
        catalog.clear();
        ana = progress.user("Ana", "USER");
        anaToken = JwtTestTokens.valid(ana, progress.email("Ana"), "USER");
    }

    @Test
    void shouldListFromTheMostRecentlyWatchedNotFromTheNewestMovie() throws Exception {
        long older = catalog.movieWithVideo("Filme antigo", "READY", BASE, 600, "Drama");
        long newer = catalog.movieWithVideo("Filme novo", "READY", BASE.plusSeconds(60), 600, "Drama");
        progress.progress(ana, newer, 100, false, BASE.plusSeconds(10));
        progress.progress(ana, older, 200, false, BASE.plusSeconds(20));

        continueWatching(anaToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].movieId", contains((int) older, (int) newer)));
    }

    @Test
    void shouldBreakTiesByTheMovieId() throws Exception {
        long first = catalog.movieWithVideo("Primeiro", "READY", BASE, 600, "Drama");
        long second = catalog.movieWithVideo("Segundo", "READY", BASE, 600, "Drama");
        progress.progress(ana, first, 100, false, BASE);
        progress.progress(ana, second, 100, false, BASE);

        continueWatching(anaToken).andExpect(jsonPath("$[*].movieId", contains((int) second, (int) first)));
    }

    @Test
    void shouldDescribeEachMovieForTheRow() throws Exception {
        long id = catalog.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");
        progress.progress(ana, id, 212, false, BASE);

        continueWatching(anaToken)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].movieId").value(id))
                .andExpect(jsonPath("$[0].title").value("Big Buck Bunny"))
                .andExpect(jsonPath("$[0].coverUrl").value(nullValue()))
                .andExpect(jsonPath("$[0].durationSeconds").value(635))
                .andExpect(jsonPath("$[0].positionSeconds").value(212));
    }

    @Test
    void shouldLeaveOutFinishedUnstartedAndOutOfRangeProgress() throws Exception {
        long watching = catalog.movieWithVideo("Assistindo", "READY", BASE, 600, "Drama");
        long finished = catalog.movieWithVideo("Concluído", "READY", BASE, 600, "Drama");
        long unstarted = catalog.movieWithVideo("Em zero", "READY", BASE, 600, "Drama");
        long shorter = catalog.movieWithVideo("Encurtado", "READY", BASE, 600, "Drama");
        long withoutVideo = catalog.movie("Sem vídeo", "READY", BASE, "Drama");
        progress.progress(ana, watching, 100, false, BASE);
        progress.progress(ana, finished, 590, true, BASE);
        progress.progress(ana, unstarted, 0, false, BASE);
        progress.progress(ana, shorter, 601, false, BASE);
        progress.progress(ana, withoutVideo, 100, false, BASE);

        continueWatching(anaToken).andExpect(jsonPath("$[*].movieId", contains((int) watching)));
    }

    @ParameterizedTest
    @ValueSource(strings = { "DRAFT", "PROCESSING", "FAILED" })
    void shouldLeaveOutMoviesThatAreNotReadyEvenForTheAdmin(String status) throws Exception {
        long admin = progress.user("Admin", "ADMIN");
        long hidden = catalog.movieWithVideo("Indisponível", status, BASE, 600, "Drama");
        progress.progress(admin, hidden, 100, false, BASE);

        continueWatching(JwtTestTokens.valid(admin, progress.email("Admin"), "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void shouldBringBackAMovieWithTheSamePositionWhenItIsReadyAgain() throws Exception {
        long id = catalog.movieWithVideo("Volta", "FAILED", BASE, 600, "Drama");
        progress.progress(ana, id, 321, false, BASE);
        continueWatching(anaToken).andExpect(jsonPath("$", hasSize(0)));

        jdbc.update("update movies set status = 'READY' where id = ?", id);

        continueWatching(anaToken).andExpect(jsonPath("$[0].positionSeconds").value(321));
    }

    @Test
    void shouldShowAtMostTheTwentyMostRecent() throws Exception {
        long oldest = catalog.movieWithVideo("Filme mais antigo", "READY", BASE, 600, "Drama");
        progress.progress(ana, oldest, 100, false, BASE);
        for (int i = 1; i <= 20; i++) {
            long id = catalog.movieWithVideo("Filme " + i, "READY", BASE, 600, "Drama");
            progress.progress(ana, id, 100, false, BASE.plus(Duration.ofMinutes(i)));
        }

        continueWatching(anaToken)
                .andExpect(jsonPath("$", hasSize(20)))
                .andExpect(jsonPath("$[*].movieId", not(hasItem((int) oldest))));
    }

    @Test
    void shouldNotShowTheProgressOfAnotherAccount() throws Exception {
        long bruno = progress.user("Bruno", "USER");
        long id = catalog.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");
        progress.progress(bruno, id, 212, false, BASE);

        continueWatching(anaToken).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void shouldAnswerAnEmptyListWithoutProgress() throws Exception {
        continueWatching(anaToken).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void shouldRequireAuthentication() throws Exception {
        mvc.perform(get("/api/v1/progress/continue-watching")).andExpect(status().isUnauthorized());
    }

    @Nested
    @TestPropertySource(properties = "streaming.media.public-base-url=https://cdn.exemplo/")
    class WithConfiguredMediaBase {

        @Test
        void shouldBuildTheCoverAddressFromTheConfiguredBase() throws Exception {
            long id = catalog.movie("Hero", "READY", BASE, 2018, "L", 240, "covers/7.jpg", "Animação");
            jdbc.update("update movies set hls_path = 'movies/' || id || '/master.m3u8' where id = ?", id);
            progress.progress(ana, id, 100, false, BASE);

            continueWatching(anaToken).andExpect(jsonPath("$[0].coverUrl").value("https://cdn.exemplo/covers/7.jpg"));
        }
    }

    private ResultActions continueWatching(String token) throws Exception {
        return mvc.perform(get("/api/v1/progress/continue-watching")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }
}
