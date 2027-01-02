package com.streaming.media;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminOpenApiIntegrationTest {

    private static final String MOVIES = "$.paths['/api/v1/admin/movies']";
    private static final String MOVIE = "$.paths['/api/v1/admin/movies/{id}']";
    private static final String COVER = "$.paths['/api/v1/admin/movies/{id}/cover'].post";
    private static final String VIDEO = "$.paths['/api/v1/admin/movies/{id}/video'].post";

    @Autowired
    private MockMvc mvc;

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            ['/api/v1/admin/movies'].get         | 200 | 400,401,403
            ['/api/v1/admin/movies'].post        | 201 | 400,401,403
            ['/api/v1/admin/movies/{id}'].get    | 200 | 400,401,403,404
            ['/api/v1/admin/movies/{id}'].put    | 200 | 400,401,403,404
            ['/api/v1/admin/movies/{id}'].delete | 204 | 400,401,403,404,409
            ['/api/v1/admin/movies/{id}/cover'].post | 204 | 400,401,403,404,413,422
            ['/api/v1/admin/movies/{id}/video'].post | 202 | 400,401,403,404,409,413,422,503
            """)
    void shouldDocumentEachAdminRouteWithItsStatuses(String route, String success, String errors) throws Exception {
        String operation = "$.paths" + route;
        ResultActions docs = apiDocs()
                .andExpect(jsonPath(operation + ".summary").isNotEmpty())
                .andExpect(jsonPath(operation + ".responses['" + success + "']").exists());
        for (String error : List.of(errors.split(","))) {
            docs.andExpect(jsonPath(operation + ".responses['" + error + "'].content['application/problem+json'].schema['$ref']")
                    .value(endsWith("/ProblemDetail")));
        }
    }

    @Test
    void shouldDocumentTheAdminMovieShape() throws Exception {
        apiDocs()
                .andExpect(jsonPath(MOVIES + ".get.responses['200'].content[*].schema['$ref']",
                        hasItem(endsWith("/PageResponseAdminMovieResponse"))))
                .andExpect(jsonPath(MOVIE + ".get.responses['200'].content[*].schema['$ref']",
                        hasItem(endsWith("/AdminMovieResponse"))))
                .andExpect(jsonPath(MOVIES + ".post.requestBody.content['application/json'].schema['$ref']")
                        .value(endsWith("/MovieRequest")));
    }

    @Test
    void shouldDocumentTheUploadsAsRawBinaryBodies() throws Exception {
        apiDocs()
                .andExpect(jsonPath(COVER + ".requestBody.content['application/octet-stream'].schema.type").value("string"))
                .andExpect(jsonPath(COVER + ".requestBody.content['application/octet-stream'].schema.format").value("binary"))
                .andExpect(jsonPath(VIDEO + ".requestBody.content['application/octet-stream'].schema.type").value("string"))
                .andExpect(jsonPath(VIDEO + ".requestBody.content['application/octet-stream'].schema.format").value("binary"))
                .andExpect(jsonPath(VIDEO + ".responses['202'].content[*].schema['$ref']",
                        hasItem(endsWith("/VideoUploadResponse"))));
    }

    private ResultActions apiDocs() throws Exception {
        return mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }
}
