package com.streaming.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import com.streaming.identity.JwtTestTokens;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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
class AdminMovieIntegrationTest {

    private static final String ADMIN_TOKEN = JwtTestTokens.valid(1, "admin@exemplo.com", "ADMIN");
    private static final String USER_TOKEN = JwtTestTokens.valid(2, "usuario@exemplo.com", "USER");
    private static final String MOVIES = "/api/v1/admin/movies";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private MovieProcessing processing;

    private CatalogTestData data;
    private long drama;
    private long terror;

    @Autowired
    void setUp(JdbcTemplate jdbc) {
        data = new CatalogTestData(jdbc);
    }

    @BeforeEach
    void clear() {
        data.clear();
        drama = data.genreId("Drama");
        terror = data.genreId("Terror");
    }

    private static int nextYear() {
        return Year.now(ZoneOffset.UTC).getValue() + 1;
    }

    private ObjectNode validRequest() {
        ObjectNode body = json.createObjectNode();
        body.put("title", "A General");
        body.put("synopsis", "Durante a Guerra Civil americana…");
        body.put("releaseYear", 1926);
        body.put("ageRating", "L");
        body.putArray("genreIds").add(terror).add(drama);
        return body;
    }

    private ResultActions create(Object body, String token) throws Exception {
        var request = post(MOVIES).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mvc.perform(request);
    }

    private ResultActions update(long id, Object body, String token) throws Exception {
        var request = put(MOVIES + "/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body));
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mvc.perform(request);
    }

    private ResultActions getMovie(Object id, String token) throws Exception {
        var request = get(MOVIES + "/" + id);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mvc.perform(request);
    }

    private long createdId(ResultActions result) throws Exception {
        JsonNode body = json.readTree(result.andReturn().getResponse().getContentAsString());
        return body.get("id").asLong();
    }

    private static void expectFieldError(ResultActions result, String field, String message) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Dados inválidos"))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value(field))
                .andExpect(jsonPath("$.errors[0].message").value(message));
    }

    @Test
    void shouldCreateDraftMovieWithLocationAndSortedGenres() throws Exception {
        ResultActions result = create(validRequest(), ADMIN_TOKEN)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("A General"))
                .andExpect(jsonPath("$.synopsis").value("Durante a Guerra Civil americana…"))
                .andExpect(jsonPath("$.releaseYear").value(1926))
                .andExpect(jsonPath("$.ageRating").value("L"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.coverUrl").isEmpty())
                .andExpect(jsonPath("$.hasVideo").value(false))
                .andExpect(jsonPath("$.durationSeconds").isEmpty())
                .andExpect(jsonPath("$.failureMessage").isEmpty())
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andExpect(jsonPath("$.genres[*].name", contains("Drama", "Terror")));
        long id = createdId(result);

        result.andExpect(header().string(HttpHeaders.LOCATION, endsWith("/api/v1/admin/movies/" + id)));
        assertThat(data.movieRow(id).get("status")).isEqualTo("DRAFT");
    }

    @Test
    void shouldNotShowCreatedMovieInCatalog() throws Exception {
        create(validRequest(), ADMIN_TOKEN).andExpect(status().isCreated());

        mvc.perform(get("/api/v1/movies").header(HttpHeaders.AUTHORIZATION, "Bearer " + ADMIN_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void shouldTrimTitle() throws Exception {
        ObjectNode body = validRequest().put("title", "  A General  ");

        create(body, ADMIN_TOKEN).andExpect(status().isCreated()).andExpect(jsonPath("$.title").value("A General"));
    }

    @Test
    void shouldAcceptTitleWith200Characters() throws Exception {
        create(validRequest().put("title", "t".repeat(200)), ADMIN_TOKEN).andExpect(status().isCreated());
    }

    @Test
    void shouldRejectTitleWith201Characters() throws Exception {
        expectFieldError(create(validRequest().put("title", "t".repeat(201)), ADMIN_TOKEN), "title",
                "O título pode ter no máximo 200 caracteres.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void shouldRejectBlankTitle(String title) throws Exception {
        expectFieldError(create(validRequest().put("title", title), ADMIN_TOKEN), "title", "Informe o título.");
    }

    @Test
    void shouldRejectMissingTitle() throws Exception {
        ObjectNode body = validRequest();
        body.remove("title");

        expectFieldError(create(body, ADMIN_TOKEN), "title", "Informe o título.");
    }

    @Test
    void shouldAcceptSynopsisWith2000Characters() throws Exception {
        create(validRequest().put("synopsis", "s".repeat(2000)), ADMIN_TOKEN).andExpect(status().isCreated());
    }

    @Test
    void shouldRejectSynopsisWith2001Characters() throws Exception {
        expectFieldError(create(validRequest().put("synopsis", "s".repeat(2001)), ADMIN_TOKEN), "synopsis",
                "A sinopse pode ter no máximo 2000 caracteres.");
    }

    @Test
    void shouldSaveMissingSynopsisAsEmpty() throws Exception {
        ObjectNode body = validRequest();
        body.remove("synopsis");

        long id = createdId(create(body, ADMIN_TOKEN).andExpect(status().isCreated())
                .andExpect(jsonPath("$.synopsis").value("")));
        assertThat(data.movieRow(id).get("synopsis")).isEqualTo("");
    }

    @Test
    void shouldAcceptYearLimits() throws Exception {
        create(validRequest().put("releaseYear", 1888), ADMIN_TOKEN).andExpect(status().isCreated());
        create(validRequest().put("releaseYear", nextYear()), ADMIN_TOKEN).andExpect(status().isCreated());
    }

    @Test
    void shouldRejectYearBefore1888() throws Exception {
        expectFieldError(create(validRequest().put("releaseYear", 1887), ADMIN_TOKEN), "releaseYear",
                "O ano precisa estar entre 1888 e " + nextYear() + ".");
    }

    @Test
    void shouldRejectYearAfterNextYear() throws Exception {
        expectFieldError(create(validRequest().put("releaseYear", nextYear() + 1), ADMIN_TOKEN), "releaseYear",
                "O ano precisa estar entre 1888 e " + nextYear() + ".");
    }

    @Test
    void shouldRejectMissingYear() throws Exception {
        ObjectNode body = validRequest();
        body.remove("releaseYear");

        expectFieldError(create(body, ADMIN_TOKEN), "releaseYear", "Informe o ano.");
    }

    @Test
    void shouldRejectInvalidAgeRating() throws Exception {
        expectFieldError(create(validRequest().put("ageRating", "9"), ADMIN_TOKEN), "ageRating",
                "Escolha uma classificação indicativa válida.");
    }

    @Test
    void shouldRejectMissingAgeRating() throws Exception {
        ObjectNode body = validRequest();
        body.remove("ageRating");

        expectFieldError(create(body, ADMIN_TOKEN), "ageRating", "Escolha uma classificação indicativa válida.");
    }

    @Test
    void shouldRejectEmptyGenres() throws Exception {
        ObjectNode body = validRequest();
        body.putArray("genreIds");

        expectFieldError(create(body, ADMIN_TOKEN), "genreIds", "Escolha ao menos um gênero.");
    }

    @Test
    void shouldCountRepeatedGenreOnce() throws Exception {
        ObjectNode body = validRequest();
        body.putArray("genreIds").add(drama).add(drama);

        create(body, ADMIN_TOKEN).andExpect(status().isCreated())
                .andExpect(jsonPath("$.genres.length()").value(1))
                .andExpect(jsonPath("$.genres[0].name").value("Drama"));
    }

    @Test
    void shouldRejectUnknownGenre() throws Exception {
        ObjectNode body = validRequest();
        body.putArray("genreIds").add(drama).add(999_999);

        expectFieldError(create(body, ADMIN_TOKEN), "genreIds", "Gênero inexistente.");
    }

    @Test
    void shouldRejectBodyThatIsNotJson() throws Exception {
        mvc.perform(post(MOVIES).header(HttpHeaders.AUTHORIZATION, "Bearer " + ADMIN_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{não é json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Corpo da requisição inválido"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "PROCESSING", "READY", "FAILED"})
    void shouldGetMovieInAnyState(String state) throws Exception {
        long id = data.movieInState("Filme", state, "originals/1.mp4", "READY".equals(state) ? "movies/1/master.m3u8" : null,
                "READY".equals(state) ? 63 : null, "covers/1.jpg", "FAILED".equals(state) ? "A conversão falhou: x" : null);

        getMovie(id, ADMIN_TOKEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.status").value(state))
                .andExpect(jsonPath("$.coverUrl").value("/covers/1.jpg"))
                .andExpect(jsonPath("$.hasVideo").value("READY".equals(state)))
                .andExpect(jsonPath("$.originalPath").doesNotExist())
                .andExpect(jsonPath("$.hlsPath").doesNotExist());
    }

    @Test
    void shouldShowFailureMessage() throws Exception {
        long id = data.movieInState("Filme", "FAILED", null, null, null, null, "A conversão falhou: x");

        getMovie(id, ADMIN_TOKEN).andExpect(jsonPath("$.failureMessage").value("A conversão falhou: x"));
    }

    @Test
    void shouldReturn404ForMissingMovie() throws Exception {
        getMovie(999_999, ADMIN_TOKEN)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Filme não encontrado"));
    }

    @Test
    void shouldReturn400ForNonNumericId() throws Exception {
        getMovie("abc", ADMIN_TOKEN)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("id"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "PROCESSING", "READY", "FAILED"})
    void shouldUpdateInAnyStateKeepingStatus(String state) throws Exception {
        long id = data.movieInState("Antigo", state, null, null, null, null, null);
        ObjectNode body = validRequest().put("title", "Novo").put("releaseYear", 1927).put("ageRating", "12");
        body.putArray("genreIds").add(terror);

        update(id, body, ADMIN_TOKEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Novo"))
                .andExpect(jsonPath("$.releaseYear").value(1927))
                .andExpect(jsonPath("$.ageRating").value("12"))
                .andExpect(jsonPath("$.genres[*].name", contains("Terror")))
                .andExpect(jsonPath("$.status").value(state));

        Map<String, Object> row = data.movieRow(id);
        assertThat(row.get("title")).isEqualTo("Novo");
        assertThat(row.get("status")).isEqualTo(state);
    }

    @Test
    void shouldKeepReadyWhenEditingDuringConversion() throws Exception {
        long id = data.movieInState("Antigo", "PROCESSING", "originals/1.mp4", null, null, null, null);

        update(id, validRequest().put("title", "Novo"), ADMIN_TOKEN).andExpect(status().isOk());
        processing.markReady(id, "movies/" + id + "/master.m3u8", 63);
        update(id, validRequest().put("title", "Mais novo"), ADMIN_TOKEN).andExpect(status().isOk());

        Map<String, Object> row = data.movieRow(id);
        assertThat(row.get("status")).isEqualTo("READY");
        assertThat(row.get("title")).isEqualTo("Mais novo");
        assertThat(row.get("hls_path")).isEqualTo("movies/" + id + "/master.m3u8");
    }

    @Test
    void shouldValidateUpdate() throws Exception {
        long id = data.movieInState("Antigo", "DRAFT", null, null, null, null, null);

        expectFieldError(update(id, validRequest().put("title", " "), ADMIN_TOKEN), "title", "Informe o título.");
    }

    @Test
    void shouldReturn404WhenUpdatingMissingMovie() throws Exception {
        update(999_999, validRequest(), ADMIN_TOKEN).andExpect(status().isNotFound());
    }

    @Test
    void shouldRequireTokenForEveryRoute() throws Exception {
        long id = data.movieInState("Filme", "DRAFT", null, null, null, null, null);

        getMovie(id, null).andExpect(status().isUnauthorized());
        create(validRequest(), null).andExpect(status().isUnauthorized());
        update(id, validRequest(), null).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldForbidUserRole() throws Exception {
        long id = data.movieInState("Filme", "DRAFT", null, null, null, null, null);

        getMovie(id, USER_TOKEN).andExpect(status().isForbidden());
        create(validRequest(), USER_TOKEN).andExpect(status().isForbidden());
        update(id, validRequest(), USER_TOKEN).andExpect(status().isForbidden());
        assertThat(data.movieRow(id).get("title")).isEqualTo("Filme");
    }

    @Test
    void shouldListAllFieldErrorsAtOnce() throws Exception {
        ObjectNode body = json.createObjectNode();
        body.putArray("genreIds");

        create(body, ADMIN_TOKEN)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field",
                        contains(List.of("ageRating", "genreIds", "releaseYear", "title").toArray())));
    }
}
