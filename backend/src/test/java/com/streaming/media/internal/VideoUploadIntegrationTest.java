package com.streaming.media.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import com.streaming.catalog.CatalogTestData;
import com.streaming.catalog.MovieNotFoundException;
import com.streaming.identity.JwtTestTokens;
import com.streaming.media.MediaTestSupport;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import org.springframework.test.web.servlet.ResultActions;

// no pacote interno para chamar o serviço direto e provar que o corpo não é lido nas recusas antecipadas
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, FakeTranscoder.class})
@TestPropertySource(properties = "streaming.media.max-video-size=1MB")
class VideoUploadIntegrationTest {

    private static final String ADMIN_TOKEN = JwtTestTokens.valid(1, "admin@exemplo.com", "ADMIN");
    private static final String USER_TOKEN = JwtTestTokens.valid(2, "usuario@exemplo.com", "USER");
    private static final int TWO_MB = 2 * 1024 * 1024;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private VideoUploadService uploads;

    @Autowired
    private ConversionSlots slots;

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

    // nenhuma conversão pode ficar presa na única thread do executor nem rodar durante o teste seguinte
    @AfterEach
    void releaseConversions() {
        FakeTranscoder.release();
        await().atMost(Duration.ofSeconds(10))
                .until(() -> transcodingExecutor.getActiveCount() == 0 && transcodingExecutor.getQueueSize() == 0);
    }

    private long movie(String status) {
        return data.movieInState("Filme", status, null, null, null, null, null);
    }

    private Path smallVideo() {
        return MediaTestSupport.video(samples, "filme.mp4", 320, 180, false);
    }

    private ResultActions upload(Object id, byte[] body, String token, HttpHeaders extraHeaders) throws Exception {
        var request = post("/api/v1/admin/movies/" + id + "/video")
                .headers(extraHeaders)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(body);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mvc.perform(request);
    }

    private ResultActions upload(long id, Path video) throws Exception {
        return upload(id, Files.readAllBytes(video), ADMIN_TOKEN, new HttpHeaders());
    }

    private void expectUnchanged(long id, String status) {
        assertThat(data.movieRow(id).get("status")).isEqualTo(status);
        assertThat(data.movieRow(id).get("original_path")).isNull();
        assertThat(MediaTestSupport.tempEntries(mediaRoot)).isEmpty();
        assertThat(originals()).isEmpty();
    }

    private List<String> originals() {
        try (Stream<Path> files = Files.list(mediaRoot.resolve("originals"))) {
            return files.map(file -> file.getFileName().toString()).toList();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static InputStream unreadable() {
        return new InputStream() {
            @Override
            public int read() {
                throw new AssertionError("o corpo não devia ser lido");
            }
        };
    }

    private void expectAcceptedIntoProcessing(long id) {
        Map<String, Object> row = data.movieRow(id);
        assertThat(row.get("status")).isEqualTo("PROCESSING");
        assertThat(row.get("failure_message")).isNull();
        assertThat(row.get("original_path")).isEqualTo("originals/" + id + ".mp4");
        assertThat(mediaRoot.resolve("originals/" + id + ".mp4")).exists();
        assertThat(MediaTestSupport.tempEntries(mediaRoot)).noneMatch(name -> name.startsWith("upload-"));
    }

    @Test
    void shouldAcceptVideoForDraftAndFinishWhenTheConversionEnds() throws Exception {
        long id = movie("DRAFT");

        upload(id, smallVideo())
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.movieId").value(id))
                .andExpect(jsonPath("$.status").value("PROCESSING"));
        expectAcceptedIntoProcessing(id);

        FakeTranscoder.release();
        await().atMost(Duration.ofSeconds(10)).until(() -> "READY".equals(data.movieRow(id).get("status")));
        Map<String, Object> row = data.movieRow(id);
        assertThat(row.get("hls_path")).isEqualTo("movies/" + id + "/master.m3u8");
        assertThat(row.get("duration_seconds")).isEqualTo(3);
        assertThat(mediaRoot.resolve("movies/" + id + "/master.m3u8")).exists();
    }

    @Test
    void shouldAcceptVideoForFailedMovieClearingTheMessage() throws Exception {
        long id = data.movieInState("Falhou", "FAILED", "originals/0.mp4", null, null, null, "A conversão falhou: x");

        upload(id, smallVideo()).andExpect(status().isAccepted());

        expectAcceptedIntoProcessing(id);
    }

    @Test
    void shouldReplaceAnOriginalOfAnotherContainer() throws Exception {
        long id = data.movieInState("Falhou", "FAILED", null, null, null, null, "A conversão falhou: x");
        Files.writeString(mediaRoot.resolve("originals/" + id + ".mkv"), "original antigo");

        upload(id, smallVideo()).andExpect(status().isAccepted());

        assertThat(originals()).containsExactly(id + ".mp4");
    }

    @Test
    void shouldIgnoreTheFileNameSentByTheBrowser() throws Exception {
        long id = movie("DRAFT");
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"../../etc/passwd.mp4\"");

        upload(id, Files.readAllBytes(smallVideo()), ADMIN_TOKEN, headers).andExpect(status().isAccepted());

        expectAcceptedIntoProcessing(id);
        assertThat(mediaRoot.resolve("etc")).doesNotExist();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PROCESSING", "READY"})
    void shouldRefuseMoviesThatDoNotAcceptVideo(String state) throws Exception {
        long id = movie(state);

        upload(id, smallVideo())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Envio não permitido"))
                .andExpect(jsonPath("$.detail").value("Só filmes em rascunho ou com falha recebem vídeo."));
        assertThat(data.movieRow(id).get("status")).isEqualTo(state);
        assertThat(MediaTestSupport.tempEntries(mediaRoot)).isEmpty();
    }

    @Test
    void shouldRefuseBeforeReadingTheBodyWhenTheMovieDoesNotAcceptVideo() {
        long id = movie("READY");

        assertThatThrownBy(() -> uploads.upload(id, unreadable(), 100L)).isInstanceOf(VideoNotAcceptedException.class);
    }

    @Test
    void shouldRefuseByContentLengthBeforeReadingTheBody() {
        long id = movie("DRAFT");

        assertThatThrownBy(() -> uploads.upload(id, unreadable(), (long) TWO_MB))
                .isInstanceOf(FileTooLargeException.class);
        expectUnchanged(id, "DRAFT");
    }

    @Test
    void shouldRefuseByCountingWhenThereIsNoContentLength() {
        long id = movie("DRAFT");

        assertThatThrownBy(() -> uploads.upload(id, new ByteArrayInputStream(new byte[TWO_MB]), null))
                .isInstanceOf(FileTooLargeException.class);
        expectUnchanged(id, "DRAFT");
    }

    @Test
    void shouldAnswer413WithTheLimitInForce() throws Exception {
        long id = movie("DRAFT");

        upload(id, new byte[TWO_MB], ADMIN_TOKEN, new HttpHeaders())
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.title").value("Arquivo grande demais"))
                .andExpect(jsonPath("$.detail").value("O vídeo pode ter no máximo 1 MB."));
        expectUnchanged(id, "DRAFT");
    }

    @Test
    void shouldRefuseAnEmptyBody() throws Exception {
        long id = movie("DRAFT");

        upload(id, new byte[0], ADMIN_TOKEN, new HttpHeaders())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Arquivo ausente"))
                .andExpect(jsonPath("$.detail").value("Envie o arquivo no corpo da requisição."));
        expectUnchanged(id, "DRAFT");
    }

    @ParameterizedTest
    @ValueSource(strings = {"text", "png", "wav", "playlist", "cut"})
    void shouldRefuseWhatIsNotAnAcceptedVideo(String kind) throws Exception {
        long id = movie("DRAFT");
        Path file = switch (kind) {
            case "text" -> MediaTestSupport.text(samples, "nota.mp4", "não sou um vídeo");
            case "png" -> MediaTestSupport.image(samples, "capa.png");
            case "wav" -> MediaTestSupport.audioOnly(samples, "som.wav");
            case "playlist" -> MediaTestSupport.playlist(samples, "lista.m3u8");
            default -> MediaTestSupport.firstBytes(MediaTestSupport.video(samples, "inteiro.mp4", 640, 360, true),
                    samples.resolve("cortado.mp4"), 2048);
        };

        upload(id, file)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.title").value("Vídeo não reconhecido"))
                .andExpect(jsonPath("$.detail").value(
                        "O arquivo não é um vídeo em formato aceito (MP4, MOV, MKV, WebM, AVI ou MPEG-TS)."));
        expectUnchanged(id, "DRAFT");
    }

    @Test
    void shouldLetOnlyOneOfTwoSimultaneousUploadsThrough() throws Exception {
        long id = movie("DRAFT");
        byte[] video = Files.readAllBytes(smallVideo());
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            List<Future<String>> results = new ArrayList<>();
            Callable<String> attempt = () -> {
                go.await();
                try {
                    return uploads.upload(id, new ByteArrayInputStream(video), (long) video.length).status();
                } catch (VideoNotAcceptedException e) {
                    return "409";
                }
            };
            results.add(threads.submit(attempt));
            results.add(threads.submit(attempt));
            go.countDown();

            List<String> outcomes = new ArrayList<>();
            for (Future<String> result : results) {
                outcomes.add(result.get());
            }
            assertThat(outcomes).containsExactlyInAnyOrder("PROCESSING", "409");
            assertThat(originals()).containsExactly(id + ".mp4");
        } finally {
            threads.shutdownNow();
        }
    }

    @Test
    void shouldAnswer404WhenTheMovieIsDeletedDuringTheUpload() throws Exception {
        long id = movie("DRAFT");
        byte[] video = Files.readAllBytes(smallVideo());
        InputStream deletesAtTheEnd = new ByteArrayInputStream(video) {
            @Override
            public synchronized int read(byte[] buffer, int offset, int length) {
                int read = super.read(buffer, offset, length);
                if (read == -1) {
                    jdbc.update("delete from movies where id = ?", id);
                }
                return read;
            }
        };

        assertThatThrownBy(() -> uploads.upload(id, deletesAtTheEnd, (long) video.length))
                .isInstanceOf(MovieNotFoundException.class);
        assertThat(MediaTestSupport.tempEntries(mediaRoot)).isEmpty();
        assertThat(originals()).isEmpty();
    }

    @Test
    void shouldAnswer404ForAMissingMovie() throws Exception {
        upload(999_999, smallVideo())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Filme não encontrado"));
    }

    @Test
    void shouldAnswer400ForANonNumericId() throws Exception {
        upload("abc", new byte[10], ADMIN_TOKEN, new HttpHeaders()).andExpect(status().isBadRequest());
    }

    @Test
    void shouldRequireAnAdmin() throws Exception {
        long id = movie("DRAFT");
        byte[] video = Files.readAllBytes(smallVideo());

        upload(id, video, null, new HttpHeaders()).andExpect(status().isUnauthorized());
        upload(id, video, USER_TOKEN, new HttpHeaders()).andExpect(status().isForbidden());
        expectUnchanged(id, "DRAFT");
    }

    @Nested
    @TestPropertySource(properties = "streaming.media.transcode-queue-capacity=0")
    class WithoutQueue {

        @Test
        void shouldAnswer503WhileTheOnlySlotIsTakenAndAcceptOnceItIsFree() throws Exception {
            long first = movie("DRAFT");
            long second = data.movieInState("Segundo", "DRAFT", null, null, null, null, null);
            upload(first, smallVideo()).andExpect(status().isAccepted());

            upload(second, smallVideo())
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string(HttpHeaders.RETRY_AFTER, "60"))
                    .andExpect(jsonPath("$.title").value("Fila de conversão cheia"))
                    .andExpect(jsonPath("$.detail").value(
                            "Já há conversões demais na fila. Tente de novo em alguns minutos."));
            assertThat(data.movieRow(second).get("status")).isEqualTo("DRAFT");
            assertThat(MediaTestSupport.tempEntries(mediaRoot)).noneMatch(name -> name.startsWith("upload-"));

            FakeTranscoder.release();
            await().atMost(Duration.ofSeconds(10)).until(() -> "READY".equals(data.movieRow(first).get("status")));
            await().atMost(Duration.ofSeconds(10)).until(() -> transcodingExecutor.getActiveCount() == 0);
            upload(second, smallVideo()).andExpect(status().isAccepted());
        }

        // o job libera o lugar no próprio finally, com a thread ainda ocupada: o executor não pode recusar o próximo
        @Test
        void shouldAcceptAnUploadThatTakesTheSlotWhileThePreviousJobIsStillFinishing() throws Exception {
            long first = movie("DRAFT");
            long second = data.movieInState("Segundo", "DRAFT", null, null, null, null, null);
            upload(first, smallVideo()).andExpect(status().isAccepted());
            slots.release();
            try {
                upload(second, smallVideo()).andExpect(status().isAccepted());
                assertThat(data.movieRow(second).get("status")).isEqualTo("PROCESSING");

                FakeTranscoder.release();
                await().atMost(Duration.ofSeconds(10)).until(() -> "READY".equals(data.movieRow(second).get("status")));
            } finally {
                // devolve o lugar emprestado acima, para o contador voltar ao que era
                await().atMost(Duration.ofSeconds(10)).until(slots::tryReserve);
            }
        }
    }
}
