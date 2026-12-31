package com.streaming.catalog;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CatalogOpenApiIntegrationTest {

    private static final String MOVIES = "$.paths['/api/v1/movies'].get";
    private static final String MOVIE = "$.paths['/api/v1/movies/{id}'].get";
    private static final String GENRES = "$.paths['/api/v1/genres'].get";

    @Autowired
    private MockMvc mvc;

    @Test
    void shouldDocumentTheMovieListWithItsParametersAndErrors() throws Exception {
        apiDocs()
                .andExpect(jsonPath(MOVIES + ".summary").isNotEmpty())
                .andExpect(jsonPath(MOVIES + ".parameters[*].name",
                        containsInAnyOrder("search", "genreId", "page", "size")))
                .andExpect(jsonPath(MOVIES + ".responses['200'].content[*].schema['$ref']", hasItem(endsWith("/PageResponseMovieSummaryResponse"))))
                .andExpect(jsonPath(MOVIES + ".responses['400'].content['application/problem+json']").exists())
                .andExpect(jsonPath(MOVIES + ".responses['401'].content['application/problem+json']").exists())
                .andExpect(jsonPath(MOVIES, not(hasKey("security"))));
    }

    @Test
    void shouldDocumentTheMovieDetailWithNotFound() throws Exception {
        apiDocs()
                .andExpect(jsonPath(MOVIE + ".summary").isNotEmpty())
                .andExpect(jsonPath(MOVIE + ".responses['200'].content[*].schema['$ref']", hasItem(endsWith("/MovieDetailResponse"))))
                .andExpect(jsonPath(MOVIE + ".responses['400'].content['application/problem+json']").exists())
                .andExpect(jsonPath(MOVIE + ".responses['401'].content['application/problem+json']").exists())
                .andExpect(jsonPath(MOVIE + ".responses['404'].content['application/problem+json']").exists())
                .andExpect(jsonPath(MOVIE, not(hasKey("security"))));
    }

    @Test
    void shouldDocumentTheGenreList() throws Exception {
        apiDocs()
                .andExpect(jsonPath(GENRES + ".summary").isNotEmpty())
                .andExpect(jsonPath(GENRES + ".responses['200'].content[*].schema['$ref']", hasItem(endsWith("/PageResponseGenreResponse"))))
                .andExpect(jsonPath(GENRES + ".responses['400'].content['application/problem+json']").exists())
                .andExpect(jsonPath(GENRES + ".responses['401'].content['application/problem+json']").exists())
                .andExpect(jsonPath(GENRES, not(hasKey("security"))));
    }

    private ResultActions apiDocs() throws Exception {
        return mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }
}
