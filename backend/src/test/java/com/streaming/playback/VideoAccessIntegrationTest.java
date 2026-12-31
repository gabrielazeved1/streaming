package com.streaming.playback;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import com.streaming.catalog.CatalogTestData;
import com.streaming.identity.JwtTestTokens;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// o nginx só aceita 2xx, 401 e 403 do auth_request, então tudo que não libera sai como 403 e sem corpo
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class VideoAccessIntegrationTest {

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

    @ParameterizedTest
    @CsvSource({ "master.m3u8,USER", "720p/seg_00001.ts,USER", "master.m3u8,ADMIN", "720p/index.m3u8,ADMIN" })
    void shouldAllowTheFilesOfAReadyMovie(String file, String role) throws Exception {
        long id = data.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");

        access("/videos/movies/" + id + "/" + file, tokenFor(role))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
    }

    @Test
    void shouldAskForAuthenticationWithoutToken() throws Exception {
        long id = data.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");

        mvc.perform(get("/internal/video-access").header("X-Original-URI", "/videos/movies/" + id + "/master.m3u8"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldAskForAuthenticationWithAnInvalidToken() throws Exception {
        long id = data.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");
        String uri = "/videos/movies/" + id + "/master.m3u8";

        access(uri, JwtTestTokens.expired(2, "usuario@exemplo.com", "USER")).andExpect(status().isUnauthorized());
        access(uri, JwtTestTokens.signedWithOtherKey(2, "usuario@exemplo.com", "USER"))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @CsvSource({ "DRAFT,USER", "PROCESSING,USER", "FAILED,USER", "DRAFT,ADMIN", "PROCESSING,ADMIN", "FAILED,ADMIN" })
    void shouldDenyTheFilesOfMoviesThatAreNotReady(String status, String role) throws Exception {
        long id = data.movieWithVideo("Indisponível", status, BASE, 60, "Drama");

        access("/videos/movies/" + id + "/master.m3u8", tokenFor(role))
                .andExpect(status().isForbidden())
                .andExpect(content().string(""));
    }

    @ParameterizedTest
    @ValueSource(strings = { "USER", "ADMIN" })
    void shouldDenyTheFilesOfAMissingMovie(String role) throws Exception {
        access("/videos/movies/999999/master.m3u8", tokenFor(role)).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/videos/movies/abc/master.m3u8",
        "/videos/movies/{id}/../{id}/master.m3u8",
        "/videos/movies/{id}//master.m3u8",
        "/videos/originals/{id}.mp4",
        "/videos/movies/{id}/master.mp4",
        "/videos/movies/{id}/720p/extra/seg_00001.ts",
        "/videos/movies/1234567890123456789/master.m3u8",
        "/videos/movies/{id}/master.m3u8?token=x"
    })
    void shouldDenyAddressesOutsideTheExpectedFormat(String uri) throws Exception {
        long id = data.movieWithVideo("Big Buck Bunny", "READY", BASE, 635, "Animação");

        access(uri.replace("{id}", Long.toString(id)), USER_TOKEN)
                .andExpect(status().isForbidden())
                .andExpect(content().string(""));
    }

    @Test
    void shouldDenyWhenTheOriginalAddressIsMissing() throws Exception {
        mvc.perform(get("/internal/video-access").header(HttpHeaders.AUTHORIZATION, "Bearer " + USER_TOKEN))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldKeepTheOtherInternalRoutesClosed() throws Exception {
        mvc.perform(get("/internal/qualquer-outra").header(HttpHeaders.AUTHORIZATION, "Bearer " + ADMIN_TOKEN))
                .andExpect(status().isForbidden());
    }

    private ResultActions access(String originalUri, String token) throws Exception {
        return mvc.perform(get("/internal/video-access")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("X-Original-URI", originalUri));
    }

    private static String tokenFor(String role) {
        return role.equals("ADMIN") ? ADMIN_TOKEN : USER_TOKEN;
    }
}
