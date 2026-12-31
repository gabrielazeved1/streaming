package com.streaming.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.streaming.TestcontainersConfiguration;
import com.streaming.identity.JwtTestTokens;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MovieListIntegrationTest {

    private static final String MOVIES = "/api/v1/movies";
    private static final String USER_TOKEN = JwtTestTokens.valid(2, "usuario@exemplo.com", "USER");
    private static final String ADMIN_TOKEN = JwtTestTokens.valid(1, "admin@exemplo.com", "ADMIN");
    private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private MockMvc mvc;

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
    void shouldListOnlyReadyMoviesForRegularUserAndAdmin() throws Exception {
        data.movie("Rascunho", "DRAFT", BASE, "Drama");
        data.movie("Convertendo", "PROCESSING", BASE, "Drama");
        data.movie("Com falha", "FAILED", BASE, "Drama");
        data.movie("Disponível", "READY", BASE, "Drama");

        for (String token : List.of(USER_TOKEN, ADMIN_TOKEN)) {
            list(get(MOVIES), token)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[*].title", contains("Disponível")));
        }
    }

    @Test
    void shouldOrderByNewestFirstBreakingTiesByIdDescending() throws Exception {
        data.movie("Antigo", "READY", BASE, "Drama");
        long tieFirst = data.movie("Empate 1", "READY", BASE.plusSeconds(60), "Drama");
        long tieSecond = data.movie("Empate 2", "READY", BASE.plusSeconds(60), "Drama");
        data.movie("Novo", "READY", BASE.plusSeconds(120), "Drama");

        assertThat(tieSecond).isGreaterThan(tieFirst);
        list(get(MOVIES), USER_TOKEN)
                .andExpect(jsonPath("$.content[*].title", contains("Novo", "Empate 2", "Empate 1", "Antigo")));
    }

    @Test
    void shouldPaginateShowingEachMovieExactlyOnce() throws Exception {
        for (int i = 0; i < 25; i++) {
            data.movie("Filme " + i, "READY", BASE.plusSeconds(i % 3), "Drama");
        }

        String first = list(get(MOVIES), USER_TOKEN)
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(25))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(20))
                .andReturn().getResponse().getContentAsString();
        String second = list(get(MOVIES).param("page", "1"), USER_TOKEN)
                .andExpect(jsonPath("$.content.length()").value(5))
                .andReturn().getResponse().getContentAsString();

        List<Integer> ids = new ArrayList<>(JsonPath.read(first, "$.content[*].id"));
        ids.addAll(JsonPath.read(second, "$.content[*].id"));
        assertThat(ids).hasSize(25).doesNotHaveDuplicates();
    }

    @Test
    void shouldAnswerEmptyPageBeyondTheLastKeepingTotals() throws Exception {
        data.movie("Único", "READY", BASE, "Drama");

        list(get(MOVIES).param("page", "9"), USER_TOKEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void shouldCapPageSizeAtOneHundred() throws Exception {
        list(get(MOVIES).param("size", "500"), USER_TOKEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void shouldBuildCoverUrlFromTheRelativePath() throws Exception {
        data.movie("Com capa", "READY", BASE.plusSeconds(1), 1922, "14", null, "covers/7.jpg", "Terror");
        data.movie("Sem capa", "READY", BASE, "Drama");

        list(get(MOVIES), USER_TOKEN)
                .andExpect(jsonPath("$.content[0].coverUrl").value("/covers/7.jpg"))
                .andExpect(jsonPath("$.content[1].coverUrl").isEmpty());
    }

    @Test
    void shouldReturnSummaryFieldsWithGenresInAlphabeticalOrder() throws Exception {
        data.movie("Nosferatu", "READY", BASE, 1922, "14", 5400, null, "Terror", "Fantasia");

        list(get(MOVIES), USER_TOKEN)
                .andExpect(jsonPath("$.content[0].title").value("Nosferatu"))
                .andExpect(jsonPath("$.content[0].releaseYear").value(1922))
                .andExpect(jsonPath("$.content[0].ageRating").value("14"))
                .andExpect(jsonPath("$.content[0].genres[*].name", contains("Fantasia", "Terror")))
                .andExpect(jsonPath("$.content[0]", not(hasKey("status"))))
                .andExpect(jsonPath("$.content[0]", not(hasKey("coverPath"))))
                .andExpect(jsonPath("$.content[0]", not(hasKey("hlsPath"))));
    }

    @Test
    void shouldSearchIgnoringCaseAndAccents() throws Exception {
        data.movie("Viagem à Lua", "READY", BASE, "Fantasia");
        data.movie("Um Homem com uma Câmera", "READY", BASE, "Documentário");
        data.movie("Nosferatu", "READY", BASE, "Terror");

        list(get(MOVIES).param("search", "viagem a lua"), USER_TOKEN)
                .andExpect(jsonPath("$.content[*].title", contains("Viagem à Lua")));
        list(get(MOVIES).param("search", "CAMERA"), USER_TOKEN)
                .andExpect(jsonPath("$.content[*].title", contains("Um Homem com uma Câmera")));
    }

    @Test
    void shouldIgnoreSpacesAroundTheSearch() throws Exception {
        data.movie("Sprite Fright", "READY", BASE, "Animação");
        data.movie("Hero", "READY", BASE, "Animação");

        list(get(MOVIES).param("search", "  sprite  "), USER_TOKEN)
                .andExpect(jsonPath("$.content[*].title", contains("Sprite Fright")));
    }

    @Test
    void shouldListEverythingWhenTheSearchIsBlank() throws Exception {
        data.movie("Sprite Fright", "READY", BASE, "Animação");
        data.movie("Hero", "READY", BASE, "Animação");

        for (String blank : List.of("", "   ")) {
            list(get(MOVIES).param("search", blank), USER_TOKEN).andExpect(jsonPath("$.totalElements").value(2));
        }
    }

    @Test
    void shouldTreatWildcardsAndQuotesAsPlainText() throws Exception {
        data.movie("100% Real", "READY", BASE, "Drama");
        data.movie("a_b", "READY", BASE, "Drama");
        data.movie("Barra\\Invertida", "READY", BASE, "Drama");
        data.movie("D'Artagnan", "READY", BASE, "Aventura");
        data.movie("Outro", "READY", BASE, "Drama");

        list(get(MOVIES).param("search", "%"), USER_TOKEN)
                .andExpect(jsonPath("$.content[*].title", contains("100% Real")));
        list(get(MOVIES).param("search", "_"), USER_TOKEN)
                .andExpect(jsonPath("$.content[*].title", contains("a_b")));
        list(get(MOVIES).param("search", "\\"), USER_TOKEN)
                .andExpect(jsonPath("$.content[*].title", contains("Barra\\Invertida")));
        list(get(MOVIES).param("search", "d'art"), USER_TOKEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title", contains("D'Artagnan")));
    }

    @Test
    void shouldRejectSearchLongerThanOneHundredCharacters() throws Exception {
        expectParameterProblem(get(MOVIES).param("search", "a".repeat(101)), "search",
                "A busca pode ter no máximo 100 caracteres.");
    }

    @Test
    void shouldFilterByGenreListingMultiGenreMoviesOnce() throws Exception {
        data.movie("Nosferatu", "READY", BASE, "Fantasia", "Terror");
        data.movie("Sprite Fright", "READY", BASE, "Animação", "Comédia", "Terror");
        data.movie("Rascunho de terror", "DRAFT", BASE, "Terror");
        data.movie("Metropolis", "READY", BASE, "Drama");

        list(get(MOVIES).param("genreId", String.valueOf(data.genreId("Terror"))), USER_TOKEN)
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].title", contains("Sprite Fright", "Nosferatu")));
        for (String genre : List.of("Animação", "Comédia")) {
            list(get(MOVIES).param("genreId", String.valueOf(data.genreId(genre))), USER_TOKEN)
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[*].title", contains("Sprite Fright")));
        }
    }

    @Test
    void shouldAnswerEmptyListForUnknownGenre() throws Exception {
        data.movie("Metropolis", "READY", BASE, "Drama");

        list(get(MOVIES).param("genreId", "999999"), USER_TOKEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void shouldRejectNonNumericGenre() throws Exception {
        expectParameterProblem(get(MOVIES).param("genreId", "abc"), "genreId", "Informe um número inteiro.");
    }

    @Test
    void shouldCombineSearchAndGenre() throws Exception {
        data.movie("Nosferatu", "READY", BASE, "Terror");
        data.movie("Nosferatu, o documentário", "READY", BASE, "Documentário");
        data.movie("Metropolis", "READY", BASE, "Terror");

        list(get(MOVIES).param("search", "nosferatu").param("genreId", String.valueOf(data.genreId("Terror"))),
                USER_TOKEN)
                .andExpect(jsonPath("$.content[*].title", contains("Nosferatu")));
    }

    @Test
    void shouldNotFindDraftsBySearch() throws Exception {
        data.movie("A General", "DRAFT", BASE, "Comédia");

        list(get(MOVIES).param("search", "general"), USER_TOKEN).andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void shouldRequireAuthentication() throws Exception {
        mvc.perform(get(MOVIES))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Não autenticado"));
    }

    @Test
    void shouldRejectNegativePage() throws Exception {
        expectParameterProblem(get(MOVIES).param("page", "-1"), "page", "A página não pode ser negativa.");
    }

    @Test
    void shouldRejectPageSizeBelowOne() throws Exception {
        expectParameterProblem(get(MOVIES).param("size", "0"), "size", "O tamanho da página deve ser maior que zero.");
    }

    @Test
    void shouldRejectNonNumericPage() throws Exception {
        expectParameterProblem(get(MOVIES).param("page", "abc"), "page", "Informe um número inteiro.");
    }

    private void expectParameterProblem(MockHttpServletRequestBuilder request, String field, String message)
            throws Exception {
        list(request, USER_TOKEN)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Parâmetro inválido"))
                .andExpect(jsonPath("$.detail").value("Confira os parâmetros indicados."))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value(field))
                .andExpect(jsonPath("$.errors[0].message").value(message));
    }

    private ResultActions list(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }
}
