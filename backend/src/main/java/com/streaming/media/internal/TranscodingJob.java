package com.streaming.media.internal;

import com.streaming.catalog.MovieProcessing;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Component
class TranscodingJob {

    private static final Logger log = LoggerFactory.getLogger(TranscodingJob.class);

    private final MediaStorage storage;
    private final VideoProbe probe;
    private final Transcoder transcoder;
    private final MovieProcessing movieProcessing;
    private final ConversionSlots slots;

    TranscodingJob(MediaStorage storage, VideoProbe probe, Transcoder transcoder, MovieProcessing movieProcessing,
            ConversionSlots slots) {
        this.storage = storage;
        this.probe = probe;
        this.transcoder = transcoder;
        this.movieProcessing = movieProcessing;
        this.slots = slots;
    }

    // todo caminho termina em markReady ou markFailed, para o filme nunca ficar preso em PROCESSING
    @Async("transcodingExecutor")
    void run(long movieId, String originalPath) {
        String workDir = "tmp/transcode-" + movieId + "-" + UUID.randomUUID();
        try {
            Path work = storage.resolve(workDir);
            Files.createDirectories(work);
            Optional<ProbeResult> probed = probe.probe(storage.resolve(originalPath), work.resolve("ffprobe.log"));
            if (probed.isEmpty()) {
                movieProcessing.markFailed(movieId, "A conversão falhou: o original não foi reconhecido como vídeo.");
                return;
            }
            TranscodeResult result = transcoder.transcode(movieId, storage.resolve(originalPath), probed.get(),
                    work.resolve("hls"));
            if (!result.succeeded()) {
                movieProcessing.markFailed(movieId, result.failureMessage());
                return;
            }
            String target = "movies/" + movieId;
            // uma pasta que sobrou de uma conversão manual com o script é substituída
            storage.delete(target);
            storage.move(workDir + "/hls", target);
            movieProcessing.markReady(movieId, target + "/master.m3u8",
                    (int) Math.max(1, Math.round(probed.get().durationSeconds())));
        } catch (Exception e) {
            log.error("conversão do filme {} falhou por um erro inesperado", movieId, e);
            markFailedQuietly(movieId);
        } finally {
            deleteQuietly(workDir, movieId);
            slots.release();
        }
    }

    private void markFailedQuietly(long movieId) {
        try {
            movieProcessing.markFailed(movieId, FailureMessage.unexpected());
        } catch (RuntimeException e) {
            log.error("não foi possível marcar a falha do filme {}", movieId, e);
        }
    }

    private void deleteQuietly(String path, long movieId) {
        try {
            storage.delete(path);
        } catch (RuntimeException e) {
            log.warn("não foi possível apagar {} da conversão do filme {}", path, movieId, e);
        }
    }
}
