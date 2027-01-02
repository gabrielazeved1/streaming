package com.streaming.media.internal;

import com.streaming.catalog.MovieProcessing;
import java.io.InputStream;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

// a ordem das conferências segue o research r5: barato e sem ler o corpo primeiro, mudar o estado por último
@Service
class VideoUploadService {

    private static final Logger log = LoggerFactory.getLogger(VideoUploadService.class);
    private static final List<String> EXTENSIONS = List.of("mp4", "mkv", "avi", "ts");

    private final MediaStorage storage;
    private final VideoProbe probe;
    private final MovieProcessing movieProcessing;
    private final TranscodingJob job;
    private final ConversionSlots slots;
    private final MediaProperties properties;

    VideoUploadService(MediaStorage storage, VideoProbe probe, MovieProcessing movieProcessing, TranscodingJob job,
            ConversionSlots slots, MediaProperties properties) {
        this.storage = storage;
        this.probe = probe;
        this.movieProcessing = movieProcessing;
        this.job = job;
        this.slots = slots;
        this.properties = properties;
    }

    VideoUploadResponse upload(long movieId, InputStream body, Long contentLength) {
        // as duas recusas antes de ler o corpo poupam o disco de um arquivo que seria jogado fora
        if (!movieProcessing.acceptsVideo(movieId)) {
            throw new VideoNotAcceptedException();
        }
        if (contentLength != null && contentLength > properties.maxVideoSize().toBytes()) {
            throw FileTooLargeException.video(properties.maxVideoSize());
        }
        String temp = "upload-" + movieId + "-" + UUID.randomUUID();
        try {
            if (writeTemp(body, temp) == 0) {
                throw new EmptyUploadException();
            }
            ProbeResult probed = probe.probe(storage.resolve("tmp/" + temp), storage.resolve("tmp/" + temp + ".log"))
                    .orElseThrow(UnrecognizedVideoException::new);
            if (!slots.tryReserve()) {
                throw new ConversionQueueFullException();
            }
            String original = "originals/" + movieId + "." + probed.extension();
            scheduleConversion(movieId, "tmp/" + temp, original);
            return new VideoUploadResponse(movieId, "PROCESSING");
        } finally {
            deleteQuietly("tmp/" + temp);
            deleteQuietly("tmp/" + temp + ".log");
        }
    }

    // o lugar reservado passa para o job, que o libera no fim; até o agendamento, é liberado aqui
    private void scheduleConversion(long movieId, String temp, String original) {
        boolean scheduled = false;
        try {
            if (!movieProcessing.startProcessing(movieId, original)) {
                throw new VideoNotAcceptedException();
            }
            keepOriginal(movieId, temp, original);
            schedule(movieId, original);
            scheduled = true;
        } finally {
            if (!scheduled) {
                slots.release();
            }
        }
    }

    private long writeTemp(InputStream body, String temp) {
        try {
            return storage.writeTemp(body, temp, properties.maxVideoSize().toBytes());
        } catch (LimitExceededException e) {
            throw FileTooLargeException.video(properties.maxVideoSize());
        }
    }

    // o filme já está em PROCESSING: se o disco falhar aqui, ele vai para FAILED em vez de ficar preso
    // sem o agendamento nada tiraria o filme de PROCESSING até a próxima subida
    private void schedule(long movieId, String original) {
        try {
            job.run(movieId, original);
        } catch (RuntimeException e) {
            movieProcessing.markFailed(movieId, FailureMessage.unexpected());
            throw e;
        }
    }

    private void keepOriginal(long movieId, String temp, String original) {
        try {
            for (String extension : EXTENSIONS) {
                String other = "originals/" + movieId + "." + extension;
                if (!other.equals(original)) {
                    storage.delete(other);
                }
            }
            storage.move(temp, original);
        } catch (RuntimeException e) {
            movieProcessing.markFailed(movieId, "A conversão falhou: não foi possível guardar o original.");
            throw e;
        }
    }

    private void deleteQuietly(String path) {
        try {
            storage.delete(path);
        } catch (RuntimeException e) {
            log.warn("não foi possível apagar o temporário {}", path, e);
        }
    }
}
