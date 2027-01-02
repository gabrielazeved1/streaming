package com.streaming.media.internal;

import com.streaming.catalog.MovieDeleted;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

// depois do commit a linha já não existe: um arquivo que falhe ao apagar vira sobra no disco, não erro para o admin
@Component
class MovieFilesCleaner {

    private static final Logger log = LoggerFactory.getLogger(MovieFilesCleaner.class);

    private final MediaStorage storage;

    MovieFilesCleaner(MediaStorage storage) {
        this.storage = storage;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onMovieDeleted(MovieDeleted event) {
        deleteQuietly(event.coverPath(), event.movieId());
        deleteQuietly(event.originalPath(), event.movieId());
        deleteQuietly("movies/" + event.movieId(), event.movieId());
    }

    private void deleteQuietly(String path, long movieId) {
        if (path == null) {
            return;
        }
        try {
            storage.delete(path);
        } catch (RuntimeException e) {
            log.warn("não foi possível apagar {} do filme {}", path, movieId, e);
        }
    }
}
