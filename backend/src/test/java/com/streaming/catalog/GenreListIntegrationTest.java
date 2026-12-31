package com.streaming.catalog;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import com.streaming.identity.JwtTestTokens;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class GenreListIntegrationTest {

    private static final String GENRES = "/api/v1/genres";
    private static final String TOKEN = "Bearer " + JwtTestTokens.valid(2, "usuario@exemplo.com", "USER");

    @Autowired
    private MockMvc mvc;

    @Test
    void shouldListAllGenresInPortugueseAlphabeticalOrder() throws Exception {
        mvc.perform(get(GENRES).header(HttpHeaders.AUTHORIZATION, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(10))
                .andExpect(jsonPath("$.content[*].name", contains("Ação", "Animação", "Aventura", "Comédia",
                        "Documentário", "Drama", "Fantasia", "Ficção científica", "Suspense", "Terror")))
                .andExpect(jsonPath("$.content[0].id").isNumber());
    }

    @Test
    void shouldPaginateGenres() throws Exception {
        mvc.perform(get(GENRES).param("size", "3").param("page", "1").header(HttpHeaders.AUTHORIZATION, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name", contains("Comédia", "Documentário", "Drama")))
                .andExpect(jsonPath("$.totalPages").value(4));
    }

    @Test
    void shouldRejectPageSizeBelowOne() throws Exception {
        mvc.perform(get(GENRES).param("size", "0").header(HttpHeaders.AUTHORIZATION, TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("size"));
    }

    @Test
    void shouldRequireAuthentication() throws Exception {
        mvc.perform(get(GENRES)).andExpect(status().isUnauthorized());
    }
}
