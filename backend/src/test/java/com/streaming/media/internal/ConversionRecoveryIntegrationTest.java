package com.streaming.media.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import com.streaming.catalog.CatalogTestData;
import com.streaming.identity.JwtTestTokens;
import com.streaming.media.MediaTestSupport;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

// a mesma configuração do VideoUploadIntegrationTest, para dividir o contexto do spring
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, FakeTranscoder.class})
@TestPropertySource(properties = "streaming.media.max-video-size=1MB")
class ConversionRecoveryIntegrationTest {

    private static final String ADMIN_TOKEN = JwtTestTokens.valid(1, "admin@exemplo.com", "ADMIN");

    @Autowired
    private ConversionRecovery recovery;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Value("${streaming.media.root}")
    private Path mediaRoot;

    @Autowired
    @Qualifier("transcodingExecutor")
    private ThreadPoolTaskExecutor transcodingExecutor;

    @TempDir
    private Path samples;

    private CatalogTestData data;

    @BeforeEach
    void clear() {
        data = new CatalogTestData(jdbc);
        FakeTranscoder.reset();
        data.clear();
        MediaTestSupport.clearMediaRoot(mediaRoot);
    }

    @AfterEach
    void releaseConversions() {
        FakeTranscoder.release();
        await().atMost(Duration.ofSeconds(10))
                .until(() -> transcodingExecutor.getActiveCount() == 0 && transcodingExecutor.getQueueSize() == 0);
    }

    @Test
    void shouldFailInterruptedConversionsAndCleanOnlyItsOwnTemporaryFiles() throws Exception {
        long first = data.movieInState("Um", "PROCESSING", "originals/1.mp4", null, null, null, null);
        long second = data.movieInState("Dois", "PROCESSING", "originals/2.mp4", null, null, null, null);
        long ready = data.movieInState("Três", "READY", "originals/3.mp4", "movies/3/master.m3u8", 60, null, null);
        Path tmp = mediaRoot.resolve("tmp");
        Files.writeString(tmp.resolve("upload-1-a"), "parcial");
        Files.createDirectories(tmp.resolve("transcode-1-b/360p"));
        Files.createDirectories(tmp.resolve("hls-1-c"));
        Files.createDirectories(tmp.resolve("old-1-d"));
        Files.writeString(tmp.resolve("conversao.lock"), "");

        recovery.afterSingletonsInstantiated();

        assertThat(data.movieRow(first).get("status")).isEqualTo("FAILED");
        assertThat(data.movieRow(first).get("failure_message")).isEqualTo("conversão interrompida por reinício");
        assertThat(data.movieRow(second).get("status")).isEqualTo("FAILED");
        assertThat(data.movieRow(ready).get("status")).isEqualTo("READY");
        assertThat(MediaTestSupport.tempEntries(mediaRoot)).containsExactly("conversao.lock", "hls-1-c", "old-1-d");

        Path video = MediaTestSupport.video(samples, "filme.mp4", 320, 180, false);
        mvc.perform(post("/api/v1/admin/movies/" + first + "/video")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ADMIN_TOKEN)
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .content(Files.readAllBytes(video)))
                .andExpect(status().isAccepted());
    }
}
