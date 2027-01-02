package com.streaming.media.internal;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

// ffmpeg e ffprobe sempre por lista de argumentos e com tempo limite, nunca por shell (constituição, princípio iv)
@Component
class ProcessRunner {

    private static final int LAST_LINES = 5;
    private static final int TAIL_BYTES = 64 * 1024;

    record Result(int exitCode, boolean timedOut, List<String> lastLines) {

        boolean succeeded() {
            return !timedOut && exitCode == 0;
        }
    }

    // a saída vai para um arquivo porque um pipe cheio que ninguém lê trava o processo
    Result run(List<String> command, Duration timeout, Path logFile) {
        Process process;
        try {
            process = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .redirectOutput(logFile.toFile())
                    .start();
        } catch (IOException e) {
            throw new UncheckedIOException("não foi possível iniciar " + command.getFirst(), e);
        }
        try {
            boolean finished = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!finished) {
                process.destroyForcibly().waitFor();
                return new Result(-1, true, lastLines(logFile));
            }
            return new Result(process.exitValue(), false, lastLines(logFile));
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IllegalStateException(command.getFirst() + " interrompido", e);
        }
    }

    private static List<String> lastLines(Path logFile) {
        try (RandomAccessFile file = new RandomAccessFile(logFile.toFile(), "r")) {
            long start = Math.max(0, file.length() - TAIL_BYTES);
            byte[] tail = new byte[(int) (file.length() - start)];
            file.seek(start);
            file.readFully(tail);
            List<String> lines = Arrays.stream(new String(tail, StandardCharsets.UTF_8).split("[\r\n]+"))
                    .map(String::strip)
                    .filter(line -> !line.isEmpty() && !line.startsWith("frame="))
                    .toList();
            return lines.subList(Math.max(0, lines.size() - LAST_LINES), lines.size());
        } catch (IOException e) {
            throw new UncheckedIOException("não foi possível ler a saída em " + logFile, e);
        }
    }
}
