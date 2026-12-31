package com.streaming.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.streaming.TestcontainersConfiguration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ReadyMoviesIntegrationTest {

    private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private ReadyMovies readyMovies;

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
    void shouldFindAReadyMovieWithItsVideo() {
        long id = data.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");

        assertThat(readyMovies.findReady(id))
                .contains(new ReadyMovie(id, "Big Buck Bunny", "movies/" + id + "/master.m3u8", 635));
    }

    @Test
    void shouldFindAReadyMovieWithoutVideo() {
        long id = data.movie("Metropolis", "READY", BASE, "Drama");

        assertThat(readyMovies.findReady(id)).contains(new ReadyMovie(id, "Metropolis", null, null));
    }

    @ParameterizedTest
    @ValueSource(strings = { "DRAFT", "PROCESSING", "FAILED" })
    void shouldNotFindMoviesThatAreNotReady(String status) {
        long id = data.movieWithVideo("Indisponível", status, BASE, 60, "Drama");

        assertThat(readyMovies.findReady(id)).isEmpty();
    }

    @Test
    void shouldNotFindAMissingMovie() {
        assertThat(readyMovies.findReady(999_999)).isEmpty();
    }
}
