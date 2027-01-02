package com.streaming.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import com.streaming.catalog.CatalogTestData;
import com.streaming.identity.JwtTestTokens;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// conversão de verdade, com o ffmpeg e vídeos de 3 s gerados na hora (constituição, princípio iii)
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class TranscodingIntegrationTest {

    private static final String ADMIN_TOKEN = JwtTestTokens.valid(1, "admin@exemplo.com", "ADMIN");
    private static final String USER_TOKEN = JwtTestTokens.valid(2, "usuario@exemplo.com", "USER");
    private static final Duration CONVERSION_LIMIT = Duration.ofSeconds(60);

    @Autowired
    private MockMvc mvc;

    @Value("${streaming.media.root}")
    private Path mediaRoot;

    @TempDir
    private Path samples;

    private CatalogTestData data;

    @Autowired
    void setUp(JdbcTemplate jdbc) {
        data = new CatalogTestData(jdbc);
    }

    @BeforeEach
    void clear() {
        data.clear();
        MediaTestSupport.clearMediaRoot(mediaRoot);
    }

    private long draft() {
        return data.movieInState("Filme", "DRAFT", null, null, null, null, null);
    }

    private ResultActions upload(long id, Path video) throws Exception {
        return mvc.perform(post("/api/v1/admin/movies/" + id + "/video")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ADMIN_TOKEN)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(Files.readAllBytes(video)));
    }

    private Map<String, Object> awaitEnd(long id) {
        await().atMost(CONVERSION_LIMIT).pollInterval(Duration.ofMillis(200))
                .until(() -> !"PROCESSING".equals(data.movieRow(id).get("status")));
        return data.movieRow(id);
    }

    private void expectNoTemporaryLeft() {
        assertThat(MediaTestSupport.tempEntries(mediaRoot))
                .noneMatch(name -> name.startsWith("upload-") || name.startsWith("transcode-"));
    }

    @Test
    void shouldConvert720pWithAudioIntoTwoQualities() throws Exception {
        long id = draft();

        upload(id, MediaTestSupport.video(samples, "filme.mp4", 1280, 720, true))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.movieId").value(id))
                .andExpect(jsonPath("$.status").value("PROCESSING"));
        Map<String, Object> row = awaitEnd(id);

        assertThat(row.get("status")).isEqualTo("READY");
        assertThat(row.get("duration_seconds")).isEqualTo(3);
        assertThat(row.get("hls_path")).isEqualTo("movies/" + id + "/master.m3u8");
        assertThat(row.get("original_path")).isEqualTo("originals/" + id + ".mp4");
        assertThat(mediaRoot.resolve("originals/" + id + ".mp4")).exists();
        Path movie = mediaRoot.resolve("movies/" + id);
        assertThat(movie.resolve("master.m3u8")).content().contains("360p/index.m3u8", "720p/index.m3u8")
                .doesNotContain("1080p");
        assertThat(movie.resolve("360p/index.m3u8")).exists();
        assertThat(movie.resolve("720p/seg_00000.ts")).exists();
        assertThat(movie.resolve("1080p")).doesNotExist();
        expectNoTemporaryLeft();
    }

    @Test
    void shouldKeepASingleQualityBelow360p() throws Exception {
        long id = draft();

        upload(id, MediaTestSupport.video(samples, "mudo.mp4", 320, 180, false)).andExpect(status().isAccepted());

        assertThat(awaitEnd(id).get("status")).isEqualTo("READY");
        assertThat(mediaRoot.resolve("movies/" + id + "/master.m3u8")).content().contains("180p/index.m3u8")
                .doesNotContain("360p");
        expectNoTemporaryLeft();
    }

    @Test
    void shouldKeepTheAspectRatioOf4By3() throws Exception {
        long id = draft();

        upload(id, MediaTestSupport.video(samples, "quadrado.mp4", 640, 480, true)).andExpect(status().isAccepted());

        assertThat(awaitEnd(id).get("status")).isEqualTo("READY");
        assertThat(mediaRoot.resolve("movies/" + id + "/master.m3u8")).content().contains("RESOLUTION=480x360");
    }

    @Test
    void shouldFailWithTheFfmpegMessageWhenTheVideoCannotBeDecoded() throws Exception {
        long id = draft();

        upload(id, MediaTestSupport.undecodableVideo(samples, "quebrado.mp4")).andExpect(status().isAccepted());
        Map<String, Object> row = awaitEnd(id);

        assertThat(row.get("status")).isEqualTo("FAILED");
        assertThat((String) row.get("failure_message")).startsWith("A conversão falhou:")
                .doesNotContain(mediaRoot.toString());
        assertThat(mediaRoot.resolve("movies/" + id)).doesNotExist();
        assertThat(mediaRoot.resolve("originals/" + id + ".mp4")).exists();
        expectNoTemporaryLeft();
    }

    @Test
    void shouldDenyPlaybackWhileConverting() throws Exception {
        long id = draft();

        upload(id, MediaTestSupport.video(samples, "filme.mp4", 1280, 720, true)).andExpect(status().isAccepted());
        mvc.perform(get("/internal/video-access")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + USER_TOKEN)
                        .header("X-Original-URI", "/videos/movies/" + id + "/master.m3u8"))
                .andExpect(status().isForbidden());
        awaitEnd(id);
    }

    @Nested
    @TestPropertySource(properties = "streaming.media.transcode-timeout=10ms")
    class WithTinyTimeout {

        @Test
        void shouldFailWhenTheConversionTakesTooLong() throws Exception {
            long id = draft();

            upload(id, MediaTestSupport.video(samples, "filme.mp4", 1280, 720, true)).andExpect(status().isAccepted());
            Map<String, Object> row = awaitEnd(id);

            assertThat(row.get("status")).isEqualTo("FAILED");
            assertThat((String) row.get("failure_message")).startsWith("A conversão passou do tempo limite");
            assertThat(mediaRoot.resolve("movies/" + id)).doesNotExist();
            expectNoTemporaryLeft();
        }
    }
}
