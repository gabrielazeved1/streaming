package com.streaming.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.streaming.TestcontainersConfiguration;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MovieProcessingIntegrationTest {

    @Autowired
    private MovieProcessing processing;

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
    @ValueSource(strings = {"DRAFT", "FAILED"})
    void shouldAcceptVideoInDraftOrFailed(String status) {
        long id = data.movieInState("Filme", status, null, null, null, null, null);

        assertThat(processing.acceptsVideo(id)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PROCESSING", "READY"})
    void shouldNotAcceptVideoInProcessingOrReady(String status) {
        long id = data.movieInState("Filme", status, null, null, null, null, null);

        assertThat(processing.acceptsVideo(id)).isFalse();
    }

    @Test
    void shouldReportMissingMovieWhenCheckingVideo() {
        assertThatThrownBy(() -> processing.acceptsVideo(999_999)).isInstanceOf(MovieNotFoundException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "FAILED"})
    void shouldStartProcessingAndClearFailure(String status) {
        long id = data.movieInState("Filme", status, null, null, null, null, "falhou antes");
        Instant before = Instant.now();

        boolean started = processing.startProcessing(id, "originals/" + id + ".mp4");

        Map<String, Object> row = data.movieRow(id);
        assertThat(started).isTrue();
        assertThat(row.get("status")).isEqualTo("PROCESSING");
        assertThat(row.get("original_path")).isEqualTo("originals/" + id + ".mp4");
        assertThat(row.get("failure_message")).isNull();
        assertThat(updatedAt(row)).isBetween(before, Instant.now());
    }

    @ParameterizedTest
    @ValueSource(strings = {"PROCESSING", "READY"})
    void shouldNotStartProcessingInProcessingOrReady(String status) {
        long id = data.movieInState("Filme", status, "originals/antigo.mp4", null, null, null, null);
        Map<String, Object> before = data.movieRow(id);

        boolean started = processing.startProcessing(id, "originals/" + id + ".mp4");

        assertThat(started).isFalse();
        assertThat(data.movieRow(id)).isEqualTo(before);
    }

    @Test
    void shouldReportMissingMovieWhenStartingProcessing() {
        assertThatThrownBy(() -> processing.startProcessing(999_999, "originals/999999.mp4"))
                .isInstanceOf(MovieNotFoundException.class);
    }

    @Test
    void shouldLetOnlyOneOfTwoSimultaneousUploadsStart() throws Exception {
        long id = data.movieInState("Filme", "DRAFT", null, null, null, null, null);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                results.add(threads.submit(() -> {
                    go.await();
                    return processing.startProcessing(id, "originals/" + id + ".mp4");
                }));
            }
            go.countDown();

            int started = 0;
            for (Future<Boolean> result : results) {
                started += result.get() ? 1 : 0;
            }
            assertThat(started).isEqualTo(1);
        } finally {
            threads.shutdownNow();
        }
    }

    @Test
    void shouldMarkReadyWithPathAndDuration() {
        long id = data.movieInState("Filme", "PROCESSING", "originals/1.mp4", null, null, null, null);

        processing.markReady(id, "movies/" + id + "/master.m3u8", 63);

        Map<String, Object> row = data.movieRow(id);
        assertThat(row.get("status")).isEqualTo("READY");
        assertThat(row.get("hls_path")).isEqualTo("movies/" + id + "/master.m3u8");
        assertThat(row.get("duration_seconds")).isEqualTo(63);
        assertThat(row.get("failure_message")).isNull();
    }

    @Test
    void shouldIgnoreMarkReadyOutsideProcessing() {
        long id = data.movieInState("Filme", "DRAFT", null, null, null, null, null);

        processing.markReady(id, "movies/" + id + "/master.m3u8", 63);

        assertThat(data.movieRow(id).get("status")).isEqualTo("DRAFT");
    }

    @Test
    void shouldMarkFailedWithMessage() {
        long id = data.movieInState("Filme", "PROCESSING", "originals/1.mp4", null, null, null, null);

        processing.markFailed(id, "A conversão falhou: moov atom not found");

        Map<String, Object> row = data.movieRow(id);
        assertThat(row.get("status")).isEqualTo("FAILED");
        assertThat(row.get("failure_message")).isEqualTo("A conversão falhou: moov atom not found");
    }

    @Test
    void shouldRejectFailureMessageLongerThanColumn() {
        long id = data.movieInState("Filme", "PROCESSING", "originals/1.mp4", null, null, null, null);

        assertThatThrownBy(() -> processing.markFailed(id, "x".repeat(501)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldFailOnlyInterruptedConversions() {
        long first = data.movieInState("Um", "PROCESSING", "originals/1.mp4", null, null, null, null);
        long second = data.movieInState("Dois", "PROCESSING", "originals/2.mp4", null, null, null, null);
        long ready = data.movieInState("Três", "READY", "originals/3.mp4", "movies/3/master.m3u8", 60, null, null);

        int failed = processing.failInterruptedConversions("conversão interrompida por reinício");

        assertThat(failed).isEqualTo(2);
        assertThat(data.movieRow(first).get("status")).isEqualTo("FAILED");
        assertThat(data.movieRow(second).get("failure_message")).isEqualTo("conversão interrompida por reinício");
        assertThat(data.movieRow(ready).get("status")).isEqualTo("READY");
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "PROCESSING", "READY", "FAILED"})
    void shouldReplaceCoverInAnyStateAndReturnPrevious(String status) {
        long id = data.movieInState("Filme", status, null, null, null, null, null);

        assertThat(processing.replaceCover(id, "covers/" + id + ".png")).isEmpty();
        assertThat(processing.replaceCover(id, "covers/" + id + ".jpg")).contains("covers/" + id + ".png");

        Map<String, Object> row = data.movieRow(id);
        assertThat(row.get("cover_path")).isEqualTo("covers/" + id + ".jpg");
        assertThat(row.get("status")).isEqualTo(status);
    }

    @Test
    void shouldReportMissingMovieWhenReplacingCover() {
        assertThatThrownBy(() -> processing.replaceCover(999_999, "covers/999999.png"))
                .isInstanceOf(MovieNotFoundException.class);
    }

    private static Instant updatedAt(Map<String, Object> row) {
        return ((Timestamp) row.get("updated_at")).toInstant();
    }
}
