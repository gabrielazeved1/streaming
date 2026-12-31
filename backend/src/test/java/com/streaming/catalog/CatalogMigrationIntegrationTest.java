package com.streaming.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.streaming.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CatalogMigrationIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void clearMovies() {
        jdbc.update("delete from movies");
    }

    @Test
    void shouldEnableUnaccent() {
        assertThat(jdbc.queryForObject("select unaccent('Câmera')", String.class)).isEqualTo("Camera");
    }

    @Test
    void shouldHaveThePortugueseIcuCollation() {
        assertThat(jdbc.queryForObject("select count(*) from pg_collation where collname = 'pt-BR-x-icu'",
                Integer.class)).isEqualTo(1);
    }

    @Test
    void shouldSeedTheTenGenresInPortugueseAlphabeticalOrder() {
        assertThat(jdbc.queryForList("select name from genres order by name", String.class)).containsExactly(
                "Ação", "Animação", "Aventura", "Comédia", "Documentário", "Drama", "Fantasia", "Ficção científica",
                "Suspense", "Terror");
    }

    @Test
    void shouldAcceptAValidMovieWithDefaults() {
        long id = insertMovie("Nosferatu", 1922, "14", "READY");

        assertThat(jdbc.queryForObject("select synopsis from movies where id = ?", String.class, id)).isEmpty();
        assertThat(jdbc.queryForObject("select created_at is not null and updated_at is not null from movies where id = ?",
                Boolean.class, id)).isTrue();
    }

    @Test
    void shouldStartAsDraftWhenStatusIsOmitted() {
        jdbc.update("insert into movies (title, release_year, age_rating) values ('Metropolis', 1927, '12')");

        assertThat(jdbc.queryForObject("select status from movies where title = 'Metropolis'", String.class))
                .isEqualTo("DRAFT");
    }

    @Test
    void shouldRejectBlankTitle() {
        assertThatThrownBy(() -> insertMovie("   ", 2000, "L", "READY"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectUnknownAgeRating() {
        assertThatThrownBy(() -> insertMovie("Filme", 2000, "X", "READY"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectUnknownStatus() {
        assertThatThrownBy(() -> insertMovie("Filme", 2000, "L", "FOO"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectYearBeforeCinema() {
        assertThatThrownBy(() -> insertMovie("Filme", 1887, "L", "READY"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectZeroDuration() {
        assertThatThrownBy(() -> jdbc.update("""
                insert into movies (title, release_year, age_rating, status, duration_seconds)
                values ('Filme', 2000, 'L', 'READY', 0)"""))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldDeleteGenreLinksTogetherWithTheMovie() {
        long id = insertMovie("Sherlock Jr.", 1924, "L", "READY");
        jdbc.update("insert into movie_genres (movie_id, genre_id) select ?, id from genres where name = 'Comédia'", id);

        jdbc.update("delete from movies where id = ?", id);

        assertThat(jdbc.queryForObject("select count(*) from movie_genres where movie_id = ?", Integer.class, id))
                .isZero();
    }

    @Test
    void shouldRefuseToDeleteAGenreInUse() {
        long id = insertMovie("Nosferatu", 1922, "14", "READY");
        jdbc.update("insert into movie_genres (movie_id, genre_id) select ?, id from genres where name = 'Terror'", id);

        assertThatThrownBy(() -> jdbc.update("delete from genres where name = 'Terror'"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private long insertMovie(String title, int year, String ageRating, String status) {
        return jdbc.queryForObject("""
                insert into movies (title, release_year, age_rating, status)
                values (?, ?, ?, ?) returning id""", Long.class, title, year, ageRating, status);
    }
}
