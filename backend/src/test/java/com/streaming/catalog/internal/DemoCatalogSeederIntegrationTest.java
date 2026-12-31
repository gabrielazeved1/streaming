package com.streaming.catalog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import com.streaming.catalog.CatalogTestData;
import com.streaming.identity.JwtTestTokens;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(TestcontainersConfiguration.class)
class DemoCatalogSeederIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private DemoCatalogSeeder seeder;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void clear() {
        new CatalogTestData(jdbc).clear();
    }

    @Test
    void shouldCreateTwelveReadyMoviesAndOneDraft() {
        seeder.run(new DefaultApplicationArguments());

        assertThat(jdbc.queryForObject("select count(*) from movies", Integer.class)).isEqualTo(13);
        assertThat(jdbc.queryForObject("select count(*) from movies where status = 'READY'", Integer.class))
                .isEqualTo(12);
        assertThat(jdbc.queryForList("select title from movies where status = 'DRAFT'", String.class))
                .containsExactly("A General");
    }

    @Test
    void shouldCreateMoviesWithoutCoverOrDurationButWithSynopsisAndGenres() {
        seeder.run(new DefaultApplicationArguments());

        assertThat(jdbc.queryForObject("""
                select count(*) from movies
                where cover_path is null and duration_seconds is null
                  and length(synopsis) between 1 and 2000
                  and exists (select 1 from movie_genres mg where mg.movie_id = movies.id)""", Integer.class))
                .isEqualTo(13);
    }

    @Test
    void shouldUseTheDataModelValues() {
        seeder.run(new DefaultApplicationArguments());

        assertThat(movie("Metropolis")).containsEntry("release_year", 1927).containsEntry("age_rating", "12");
        assertThat(genresOf("Metropolis")).containsExactly("Drama", "Ficção científica");
        assertThat(movie("Sprite Fright")).containsEntry("release_year", 2021).containsEntry("age_rating", "12");
        assertThat(genresOf("Sprite Fright")).containsExactly("Animação", "Comédia", "Terror");
    }

    @Test
    void shouldShowTheNewestReadyMovieFirstInTheCatalog() throws Exception {
        seeder.run(new DefaultApplicationArguments());

        mvc.perform(get("/api/v1/movies").header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + JwtTestTokens.valid(2, "usuario@exemplo.com", "USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(12))
                .andExpect(jsonPath("$.content[0].title").value("Sprite Fright"));
    }

    @Test
    void shouldNotDuplicateNorChangeMoviesWhenRunningAgain() {
        seeder.run(new DefaultApplicationArguments());
        List<Map<String, Object>> before = snapshot();

        seeder.run(new DefaultApplicationArguments());

        assertThat(jdbc.queryForObject("select count(*) from movies", Integer.class)).isEqualTo(13);
        assertThat(snapshot()).isEqualTo(before);
    }

    // os testes não usam o perfil dev, então os filmes de exemplo não podem nascer fora dele (FR-023)
    @Test
    void shouldNotCreateTheSeederOutsideDevProfile() {
        new ApplicationContextRunner()
                .withUserConfiguration(DemoCatalogSeeder.class)
                .run(context -> assertThat(context).doesNotHaveBean(DemoCatalogSeeder.class));
    }

    private Map<String, Object> movie(String title) {
        return jdbc.queryForMap("select release_year, age_rating from movies where title = ?", title);
    }

    private List<String> genresOf(String title) {
        return jdbc.queryForList("""
                select g.name from genres g
                join movie_genres mg on mg.genre_id = g.id
                join movies m on m.id = mg.movie_id
                where m.title = ? order by g.name""", String.class, title);
    }

    private List<Map<String, Object>> snapshot() {
        return jdbc.queryForList("select id, title, synopsis, status, updated_at from movies order by id");
    }
}
