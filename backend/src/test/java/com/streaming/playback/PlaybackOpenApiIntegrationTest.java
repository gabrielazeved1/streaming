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
class PlaybackOpenApiIntegrationTest {

    private static final String PLAYBACK = "$.paths['/api/v1/movies/{id}/playback'].get";

    @Autowired
    private MockMvc mvc;

    @Test
    void shouldDocumentThePlaybackWithItsErrors() throws Exception {
        apiDocs()
                .andExpect(jsonPath(PLAYBACK + ".summary").isNotEmpty())
                .andExpect(jsonPath(PLAYBACK + ".responses['200'].content[*].schema['$ref']", hasItem(endsWith("/PlaybackResponse"))))
                .andExpect(jsonPath(PLAYBACK + ".responses['400'].content['application/problem+json']").exists())
                .andExpect(jsonPath(PLAYBACK + ".responses['401'].content['application/problem+json']").exists())
                .andExpect(jsonPath(PLAYBACK + ".responses['404'].content['application/problem+json']").exists())
                .andExpect(jsonPath(PLAYBACK, not(hasKey("security"))));
    }

    @Test
    void shouldDocumentTheResumePositionInThePlaybackData() throws Exception {
        apiDocs().andExpect(jsonPath("$.components.schemas.PlaybackResponse.properties", hasKey("resumePositionSeconds")));
    }

    @Test
    void shouldLeaveTheInternalVideoAccessRouteOutOfTheDocumentation() throws Exception {
        apiDocs().andExpect(jsonPath("$.paths", not(hasKey("/internal/video-access"))));
    }

    private ResultActions apiDocs() throws Exception {
        return mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }
}
