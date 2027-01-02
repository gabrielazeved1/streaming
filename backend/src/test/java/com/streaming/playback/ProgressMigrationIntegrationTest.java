package com.streaming.playback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.streaming.TestcontainersConfiguration;
import com.streaming.catalog.CatalogTestData;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ProgressMigrationIntegrationTest {

    private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private JdbcTemplate jdbc;

    private CatalogTestData catalog;
    private ProgressTestData progress;

    @BeforeEach
    void setUp() {
        catalog = new CatalogTestData(jdbc);
        progress = new ProgressTestData(jdbc);
        progress.clear();
        catalog.clear();
    }

    @Test
    void shouldDeleteTheProgressOfEveryoneWhenTheMovieIsDeleted() {
        long movie = catalog.movieWithVideo("Hero", "READY", BASE, 240, "Animação");
        long other = catalog.movieWithVideo("Sprite Fright", "READY", BASE, 600, "Animação");
        long ana = progress.user("Ana", "USER");
        long bruno = progress.user("Bruno", "USER");
        progress.progress(ana, movie, 30, false, BASE);
        progress.progress(bruno, movie, 60, false, BASE);
        progress.progress(ana, other, 90, false, BASE);

        jdbc.update("delete from movies where id = ?", movie);

        assertThat(jdbc.queryForList("select movie_id from watch_progress", Long.class)).containsExactly(other);
    }

    @Test
    void shouldDeleteTheProgressOfAnAccountWhenTheAccountIsDeleted() {
        long movie = catalog.movieWithVideo("Hero", "READY", BASE, 240, "Animação");
        long ana = progress.user("Ana", "USER");
        long bruno = progress.user("Bruno", "USER");
        progress.progress(ana, movie, 30, false, BASE);
        progress.progress(bruno, movie, 60, false, BASE);

        jdbc.update("delete from users where id = ?", ana);

        assertThat(jdbc.queryForList("select user_id from watch_progress", Long.class)).containsExactly(bruno);
    }

    @Test
    void shouldKeepASingleProgressPerAccountAndMovie() {
        long movie = catalog.movieWithVideo("Hero", "READY", BASE, 240, "Animação");
        long ana = progress.user("Ana", "USER");
        progress.progress(ana, movie, 30, false, BASE);

        assertThatThrownBy(() -> progress.progress(ana, movie, 60, false, BASE))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectANegativePosition() {
        long movie = catalog.movieWithVideo("Hero", "READY", BASE, 240, "Animação");
        long ana = progress.user("Ana", "USER");

        assertThatThrownBy(() -> progress.progress(ana, movie, -1, false, BASE))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
