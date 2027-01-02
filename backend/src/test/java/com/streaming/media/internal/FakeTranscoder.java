package com.streaming.media.internal;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

// segura a conversão até o teste liberar, para ver o filme em PROCESSING sem depender da velocidade do ffmpeg
@TestConfiguration(proxyBeanMethods = false)
public class FakeTranscoder {

    private static volatile CountDownLatch release = new CountDownLatch(1);

    public static void reset() {
        release = new CountDownLatch(1);
    }

    public static void release() {
        release.countDown();
    }

    @Bean
    @Primary
    Transcoder fakeTranscoder() {
        return (movieId, source, probe, outputDir) -> {
            try {
                if (!release.await(30, TimeUnit.SECONDS)) {
                    return TranscodeResult.failure("o teste não liberou a conversão");
                }
                Files.createDirectories(outputDir);
                Files.writeString(outputDir.resolve("master.m3u8"), "#EXTM3U\n");
                return TranscodeResult.success();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return TranscodeResult.failure("conversão falsa interrompida");
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        };
    }
}
