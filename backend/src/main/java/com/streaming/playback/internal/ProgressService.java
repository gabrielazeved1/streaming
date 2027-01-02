package com.streaming.playback.internal;

import com.streaming.catalog.MovieNotFoundException;
import com.streaming.catalog.ReadyMovie;
import com.streaming.catalog.ReadyMovies;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ProgressService {

    // rn15: a faixa tem tamanho fixo, sem paginação (exceção aceita no plano da 005)
    private static final int CONTINUE_WATCHING_LIMIT = 20;

    private final ReadyMovies readyMovies;
    private final WatchProgressRepository progress;
    private final Clock clock;

    ProgressService(ReadyMovies readyMovies, WatchProgressRepository progress, Clock clock) {
        this.readyMovies = readyMovies;
        this.progress = progress;
        this.clock = clock;
    }

    // sem duração a rn13 não tem como ser aplicada, então o filme conta como sem vídeo
    @Transactional
    void save(long userId, long movieId, int positionSeconds) {
        ReadyMovie movie = readyMovies.findReady(movieId).orElseThrow(MovieNotFoundException::new);
        if (movie.hlsPath() == null || movie.durationSeconds() == null) {
            throw new VideoNotAvailableException();
        }
        int duration = movie.durationSeconds();
        if (!WatchProgress.isValidPosition(positionSeconds, duration)) {
            throw new InvalidPositionException();
        }
        progress.upsert(userId, movieId, positionSeconds, WatchProgress.isCompleted(positionSeconds, duration),
                clock.instant());
    }

    @Transactional(readOnly = true)
    int resumePosition(long userId, ReadyMovie movie) {
        if (movie.durationSeconds() == null) {
            return 0;
        }
        return progress.findById(new WatchProgressId(userId, movie.id()))
                .map(saved -> saved.resumePosition(movie.durationSeconds()))
                .orElse(0);
    }

    // o corte em 20 vem depois do filtro, porque só o catalog sabe quais filmes estão disponíveis, e os progressos
    // em andamento de uma pessoa nunca passam do tamanho do catálogo
    @Transactional(readOnly = true)
    List<ContinueWatchingItem> continueWatching(long userId) {
        List<WatchProgress> inProgress = progress.findInProgress(userId);
        Map<Long, ReadyMovie> movies = readyMovies.findReady(inProgress.stream().map(WatchProgress::getMovieId).toList())
                .stream()
                .collect(Collectors.toMap(ReadyMovie::id, Function.identity()));
        return inProgress.stream()
                .filter(saved -> isWatchable(movies.get(saved.getMovieId()), saved.getPositionSeconds()))
                .limit(CONTINUE_WATCHING_LIMIT)
                .map(saved -> toItem(movies.get(saved.getMovieId()), saved.getPositionSeconds()))
                .toList();
    }

    private static boolean isWatchable(ReadyMovie movie, int position) {
        return movie != null && movie.hlsPath() != null && movie.durationSeconds() != null
                && position <= movie.durationSeconds();
    }

    private static ContinueWatchingItem toItem(ReadyMovie movie, int position) {
        return new ContinueWatchingItem(movie.id(), movie.title(), movie.coverUrl(), movie.durationSeconds(), position);
    }
}
