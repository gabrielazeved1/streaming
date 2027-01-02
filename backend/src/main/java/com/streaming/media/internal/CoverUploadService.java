package com.streaming.media.internal;

import com.streaming.catalog.MovieNotFoundException;
import com.streaming.catalog.MovieProcessing;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.unit.DataSize;

@Service
class CoverUploadService {

    private static final Logger log = LoggerFactory.getLogger(CoverUploadService.class);
    private static final DataSize MAX_SIZE = DataSize.ofMegabytes(5);

    private final MediaStorage storage;
    private final MovieProcessing movieProcessing;

    CoverUploadService(MediaStorage storage, MovieProcessing movieProcessing) {
        this.storage = storage;
        this.movieProcessing = movieProcessing;
    }

    void upload(long movieId, InputStream body, Long contentLength) {
        long max = MAX_SIZE.toBytes();
        if (contentLength != null && contentLength > max) {
            throw FileTooLargeException.cover(MAX_SIZE);
        }
        // 5 mb cabem com folga na memória, e o formato precisa dos primeiros bytes antes de gravar
        byte[] image = readAtMost(body, max + 1);
        if (image.length > max) {
            throw FileTooLargeException.cover(MAX_SIZE);
        }
        if (image.length == 0) {
            throw new EmptyUploadException();
        }
        String extension = CoverFormat.extensionOf(image).orElseThrow(UnsupportedCoverException::new);
        String temp = "upload-cover-" + movieId + "-" + UUID.randomUUID();
        String cover = "covers/" + movieId + "." + extension;
        try {
            storage.writeTemp(new ByteArrayInputStream(image), temp, max);
            storage.move("tmp/" + temp, cover);
        } finally {
            deleteQuietly("tmp/" + temp);
        }
        replaceCover(movieId, cover).ifPresent(this::deleteQuietly);
    }

    private Optional<String> replaceCover(long movieId, String cover) {
        try {
            return movieProcessing.replaceCover(movieId, cover);
        } catch (MovieNotFoundException e) {
            deleteQuietly(cover);
            throw e;
        }
    }

    private static byte[] readAtMost(InputStream body, long bytes) {
        try {
            return body.readNBytes((int) bytes);
        } catch (IOException e) {
            throw new UncheckedIOException("falha ao ler a capa enviada", e);
        }
    }

    private void deleteQuietly(String path) {
        try {
            storage.delete(path);
        } catch (RuntimeException e) {
            log.warn("não foi possível apagar {}", path, e);
        }
    }
}
