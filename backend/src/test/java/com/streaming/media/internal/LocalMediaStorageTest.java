package com.streaming.media.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.util.unit.DataSize;

class LocalMediaStorageTest {

    @TempDir
    private Path root;

    private LocalMediaStorage storage;

    @BeforeEach
    void setUp() {
        storage = new LocalMediaStorage(properties(root));
    }

    private static MediaProperties properties(Path root) {
        return new MediaProperties(root, DataSize.ofGigabytes(2), 3, Duration.ofHours(2));
    }

    @Test
    void shouldCreateRootAndFoldersWhenMissing() {
        Path missing = root.resolve("nova/raiz");

        new LocalMediaStorage(properties(missing));

        assertThat(missing.resolve("originals")).isDirectory();
        assertThat(missing.resolve("movies")).isDirectory();
        assertThat(missing.resolve("covers")).isDirectory();
        assertThat(missing.resolve("tmp")).isDirectory();
    }

    @Test
    void shouldWriteTempFileAndReturnSize() throws IOException {
        long written = storage.writeTemp(new ByteArrayInputStream(new byte[1000]), "upload-1-x", 1000);

        assertThat(written).isEqualTo(1000);
        assertThat(Files.size(root.resolve("tmp/upload-1-x"))).isEqualTo(1000);
    }

    @Test
    void shouldRejectTempFileOverLimitAndDeletePartial() {
        assertThatThrownBy(() -> storage.writeTemp(new ByteArrayInputStream(new byte[1001]), "upload-1-x", 1000))
                .isInstanceOf(LimitExceededException.class);

        assertThat(root.resolve("tmp/upload-1-x")).doesNotExist();
    }

    @Test
    void shouldWriteEmptyTempFile() {
        assertThat(storage.writeTemp(new ByteArrayInputStream(new byte[0]), "upload-1-x", 1000)).isZero();
    }

    @Test
    void shouldMoveFileReplacingTarget() throws IOException {
        Files.writeString(root.resolve("tmp/novo"), "novo");
        Files.writeString(root.resolve("originals/1.mp4"), "antigo");

        storage.move("tmp/novo", "originals/1.mp4");

        assertThat(root.resolve("originals/1.mp4")).hasContent("novo");
        assertThat(root.resolve("tmp/novo")).doesNotExist();
    }

    @Test
    void shouldMoveFolderReplacingTarget() throws IOException {
        Files.createDirectories(root.resolve("tmp/transcode-1/360p"));
        Files.writeString(root.resolve("tmp/transcode-1/master.m3u8"), "novo");
        Files.createDirectories(root.resolve("movies/1"));
        Files.writeString(root.resolve("movies/1/velho.ts"), "velho");

        storage.move("tmp/transcode-1", "movies/1");

        assertThat(root.resolve("movies/1/master.m3u8")).hasContent("novo");
        assertThat(root.resolve("movies/1/360p")).isDirectory();
        assertThat(root.resolve("movies/1/velho.ts")).doesNotExist();
    }

    @Test
    void shouldDeleteFileAndFolder() throws IOException {
        Files.writeString(root.resolve("covers/1.jpg"), "capa");
        Files.createDirectories(root.resolve("movies/1/360p"));
        Files.writeString(root.resolve("movies/1/360p/seg_00000.ts"), "trecho");

        storage.delete("covers/1.jpg");
        storage.delete("movies/1");

        assertThat(root.resolve("covers/1.jpg")).doesNotExist();
        assertThat(root.resolve("movies/1")).doesNotExist();
    }

    @Test
    void shouldIgnoreDeletingWhatDoesNotExist() {
        assertThatCode(() -> storage.delete("movies/999")).doesNotThrowAnyException();
    }

    @Test
    void shouldResolveInsideRoot() {
        assertThat(storage.resolve("originals/1.mp4")).isEqualTo(root.resolve("originals/1.mp4"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"../etc/passwd", "originals/../../x", "/etc/passwd", "outra/1.mp4", "originals/",
            "tmp/../movies/1"})
    void shouldRejectPathsOutsideTheLayout(String path) {
        assertThatThrownBy(() -> storage.resolve(path)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.delete(path)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldCleanOnlyTempEntriesWithPrefixes() throws IOException {
        Path tmp = root.resolve("tmp");
        Files.writeString(tmp.resolve("upload-1-a"), "x");
        Files.createDirectories(tmp.resolve("transcode-1-b/360p"));
        Files.writeString(tmp.resolve("transcode-1-b/360p/seg.ts"), "x");
        Files.createDirectories(tmp.resolve("hls-1"));
        Files.createDirectories(tmp.resolve("old-1"));
        Files.writeString(tmp.resolve("conversao.lock"), "");

        storage.cleanTemp("upload-", "transcode-");

        assertThat(tmp.resolve("upload-1-a")).doesNotExist();
        assertThat(tmp.resolve("transcode-1-b")).doesNotExist();
        assertThat(tmp.resolve("hls-1")).isDirectory();
        assertThat(tmp.resolve("old-1")).isDirectory();
        assertThat(tmp.resolve("conversao.lock")).exists();
    }
}
