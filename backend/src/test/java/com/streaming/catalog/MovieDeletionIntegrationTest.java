package com.streaming.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import com.streaming.identity.JwtTestTokens;
import com.streaming.media.MediaTestSupport;
import com.streaming.playback.ProgressTestData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// usa a raiz de mídia dos testes (config/application.yaml) para dividir o contexto com as outras classes
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class MovieDeletionIntegrationTest {

    private static final String ADMIN_TOKEN = JwtTestTokens.valid(1, "admin@exemplo.com", "ADMIN");
    private static final String USER_TOKEN = JwtTestTokens.valid(2, "usuario@exemplo.com", "USER");

    @Autowired
    private MockMvc mvc;

    @Value("${streaming.media.root}")
    private Path mediaRoot;

    private CatalogTestData data;
    private ProgressTestData progress;

    @Autowired
    void setUp(JdbcTemplate jdbc) {
        data = new CatalogTestData(jdbc);
        progress = new ProgressTestData(jdbc);
    }

    @BeforeEach
    void clear() {
        progress.clear();
        data.clear();
        MediaTestSupport.clearMediaRoot(mediaRoot);
    }

    private long readyMovieWithFiles() throws IOException {
        long id = data.movieInState("Pronto", "READY", "originals/0.mp4", "movies/0/master.m3u8", 63, null, null);
        String original = "originals/" + id + ".mp4";
        String cover = "covers/" + id + ".jpg";
        data.paths(id, original, "movies/" + id + "/master.m3u8", cover);
        Files.writeString(mediaRoot.resolve(original), "original");
        Files.writeString(mediaRoot.resolve(cover), "capa");
        Files.createDirectories(mediaRoot.resolve("movies/" + id + "/720p"));
        Files.writeString(mediaRoot.resolve("movies/" + id + "/master.m3u8"), "#EXTM3U");
        Files.writeString(mediaRoot.resolve("movies/" + id + "/720p/seg_00000.ts"), "trecho");
        return id;
    }

    private ResultActions remove(Object id, String token) throws Exception {
        var request = delete("/api/v1/admin/movies/" + id);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mvc.perform(request);
    }

    @Test
    void shouldRemoveReadyMovieWithFilesAndEveryonesProgress() throws Exception {
        long id = readyMovieWithFiles();
        long ana = progress.user("Ana", "USER");
        long bia = progress.user("Bia", "USER");
        progress.progress(ana, id, 30, false, Instant.now());
        progress.progress(bia, id, 40, false, Instant.now());

        remove(id, ADMIN_TOKEN).andExpect(status().isNoContent());

        assertThat(data.movieCount(id)).isZero();
        assertThat(progress.progressCount()).isZero();
        assertThat(mediaRoot.resolve("originals/" + id + ".mp4")).doesNotExist();
        assertThat(mediaRoot.resolve("covers/" + id + ".jpg")).doesNotExist();
        assertThat(mediaRoot.resolve("movies/" + id)).doesNotExist();
        String anaToken = JwtTestTokens.valid(ana, progress.email("Ana"), "USER");
        mvc.perform(get("/api/v1/movies").header(HttpHeaders.AUTHORIZATION, "Bearer " + anaToken))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/progress/continue-watching").header(HttpHeaders.AUTHORIZATION, "Bearer " + anaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "FAILED"})
    void shouldRemoveMovieWithoutFiles(String state) throws Exception {
        long id = data.movieInState("Filme", state, null, null, null, null, null);

        remove(id, ADMIN_TOKEN).andExpect(status().isNoContent());

        assertThat(data.movieCount(id)).isZero();
    }

    @Test
    void shouldRefuseToRemoveMovieInProcessing() throws Exception {
        long id = data.movieInState("Convertendo", "PROCESSING", null, null, null, null, null);
        String original = "originals/" + id + ".mp4";
        data.paths(id, original, null, null);
        Files.writeString(mediaRoot.resolve(original), "original");

        remove(id, ADMIN_TOKEN)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Filme em conversão"))
                .andExpect(jsonPath("$.detail").value("Não é possível remover um filme em conversão."));

        assertThat(data.movieCount(id)).isOne();
        assertThat(mediaRoot.resolve(original)).exists();
    }

    @Test
    void shouldStillRemoveWhenAFileCannotBeDeleted(CapturedOutput output) throws Exception {
        long id = readyMovieWithFiles();
        Path locked = mediaRoot.resolve("movies/" + id);
        Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("r-xr-xr-x"));
        try {
            remove(id, ADMIN_TOKEN).andExpect(status().isNoContent());

            assertThat(data.movieCount(id)).isZero();
            assertThat(mediaRoot.resolve("covers/" + id + ".jpg")).doesNotExist();
            assertThat(mediaRoot.resolve("originals/" + id + ".mp4")).doesNotExist();
            assertThat(output).contains("não foi possível apagar movies/" + id + " do filme " + id);
        } finally {
            Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("rwxr-xr-x"));
        }
    }

    @Test
    void shouldReturn404ForMissingMovie() throws Exception {
        remove(999_999, ADMIN_TOKEN).andExpect(status().isNotFound());
    }

    @Test
    void shouldReturn400ForNonNumericId() throws Exception {
        remove("abc", ADMIN_TOKEN).andExpect(status().isBadRequest());
    }

    @Test
    void shouldRequireAdmin() throws Exception {
        long id = data.movieInState("Filme", "DRAFT", null, null, null, null, null);

        remove(id, null).andExpect(status().isUnauthorized());
        remove(id, USER_TOKEN).andExpect(status().isForbidden());
        assertThat(data.movieCount(id)).isOne();
    }
}
