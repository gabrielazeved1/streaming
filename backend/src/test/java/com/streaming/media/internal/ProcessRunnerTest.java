package com.streaming.media.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProcessRunnerTest {

    private final ProcessRunner runner = new ProcessRunner();

    @TempDir
    private Path dir;

    @Test
    void shouldReturnExitCodeZeroAndOutput() throws IOException {
        Path log = dir.resolve("saida.log");

        ProcessRunner.Result result = runner.run(List.of("ffmpeg", "-version"), Duration.ofSeconds(30), log);

        assertThat(result.exitCode()).isZero();
        assertThat(result.timedOut()).isFalse();
        assertThat(Files.readString(log)).contains("ffmpeg version");
    }

    @Test
    void shouldReturnFailureWithLastLines() {
        ProcessRunner.Result result = runner.run(List.of("ffprobe", "-v", "error", dir.resolve("nao-existe.mp4").toString()),
                Duration.ofSeconds(30), dir.resolve("saida.log"));

        assertThat(result.exitCode()).isNotZero();
        assertThat(String.join("\n", result.lastLines())).contains("nao-existe.mp4");
    }

    @Test
    void shouldKillProcessWhenTimeoutExpires() {
        long start = System.nanoTime();

        ProcessRunner.Result result = runner.run(List.of("sleep", "5"), Duration.ofSeconds(1), dir.resolve("saida.log"));

        assertThat(result.timedOut()).isTrue();
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));
        assertThat(ProcessHandle.allProcesses()
                .filter(process -> process.info().commandLine().orElse("").equals("sleep 5"))
                .filter(process -> process.parent().map(ProcessHandle::pid).orElse(-1L) == ProcessHandle.current().pid()))
                .isEmpty();
    }

    @Test
    void shouldKeepAtMostFiveLastLinesWithoutProgress() throws IOException {
        Path script = dir.resolve("linhas.txt");
        StringBuilder lines = new StringBuilder();
        for (int i = 1; i <= 8; i++) {
            lines.append("linha ").append(i).append('\n');
        }
        lines.append("frame=  100 fps= 30\n");
        Files.writeString(script, lines);

        ProcessRunner.Result result = runner.run(List.of("cat", script.toString()), Duration.ofSeconds(10),
                dir.resolve("saida.log"));

        assertThat(result.lastLines()).containsExactly("linha 4", "linha 5", "linha 6", "linha 7", "linha 8");
    }

    @Test
    void shouldPassArgumentsLiterallyWithoutShell() {
        ProcessRunner.Result result = runner.run(List.of("ffprobe", "-v", "error", "a;touch " + dir.resolve("invadido")),
                Duration.ofSeconds(30), dir.resolve("saida.log"));

        assertThat(result.exitCode()).isNotZero();
        assertThat(dir.resolve("invadido")).doesNotExist();
    }
}
