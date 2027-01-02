package com.streaming.playback;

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
class ProgressOpenApiIntegrationTest {

    private static final String SAVE = "$.paths['/api/v1/progress/{movieId}'].put";
    private static final String CONTINUE = "$.paths['/api/v1/progress/continue-watching'].get";

    @Autowired
    private MockMvc mvc;

    @Test
    void shouldDocumentSavingThePositionWithItsErrors() throws Exception {
        apiDocs()
                .andExpect(jsonPath(SAVE + ".summary").isNotEmpty())
                .andExpect(jsonPath(SAVE + ".requestBody.content[*].schema['$ref']", hasItem(endsWith("/SaveProgressRequest"))))
                .andExpect(jsonPath(SAVE + ".responses['204']").exists())
                .andExpect(jsonPath(SAVE + ".responses['400'].content['application/problem+json']").exists())
                .andExpect(jsonPath(SAVE + ".responses['401'].content['application/problem+json']").exists())
                .andExpect(jsonPath(SAVE + ".responses['404'].content['application/problem+json']").exists())
                .andExpect(jsonPath(SAVE + ".responses['422'].content['application/problem+json']").exists())
                .andExpect(jsonPath(SAVE, not(hasKey("security"))));
    }

    @Test
    void shouldDocumentTheMoviesToContinueWatching() throws Exception {
        apiDocs()
                .andExpect(jsonPath(CONTINUE + ".summary").isNotEmpty())
                .andExpect(jsonPath(CONTINUE + ".responses['200'].content[*].schema.type", hasItem("array")))
                .andExpect(jsonPath(CONTINUE + ".responses['200'].content[*].schema.items['$ref']", hasItem(endsWith("/ContinueWatchingItem"))))
                .andExpect(jsonPath(CONTINUE + ".responses['401'].content['application/problem+json']").exists())
                .andExpect(jsonPath(CONTINUE, not(hasKey("security"))));
    }

    private ResultActions apiDocs() throws Exception {
        return mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }
}
