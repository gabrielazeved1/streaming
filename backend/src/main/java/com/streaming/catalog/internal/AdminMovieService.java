package com.streaming.catalog.internal;

import static org.springframework.data.domain.Sort.Order.desc;

import com.streaming.catalog.MovieDeleted;
import com.streaming.catalog.MovieNotFoundException;
import com.streaming.catalog.MovieProcessing;
import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class AdminMovieService implements MovieProcessing {

    private static final Logger log = LoggerFactory.getLogger(AdminMovieService.class);
    private static final int FAILURE_MESSAGE_LENGTH = 500;
    // o id desempata filmes criados no mesmo instante, como no catálogo
    private static final Sort NEWEST_FIRST = Sort.by(desc("createdAt"), desc("id"));

    private final MovieRepository movies;
    private final GenreRepository genres;
    private final CoverUrls coverUrls;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    AdminMovieService(MovieRepository movies, GenreRepository genres, CoverUrls coverUrls,
            ApplicationEventPublisher events, Clock clock) {
        this.movies = movies;
        this.genres = genres;
        this.coverUrls = coverUrls;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    PageResponse<AdminMovieResponse> list(MovieStatus status, int page, int size) {
        Specification<Movie> filter = status == null
                ? Specification.unrestricted()
                : (root, query, cb) -> cb.equal(root.get("status"), status);
        return PageResponse.from(movies.findAll(filter, PageRequest.of(page, size, NEWEST_FIRST)),
                movie -> AdminMovieResponse.from(movie, coverUrls));
    }

    @Transactional(readOnly = true)
    AdminMovieResponse get(long id) {
        return AdminMovieResponse.from(find(id), coverUrls);
    }

    AdminMovieResponse create(MovieRequest request) {
        Movie movie = new Movie(request.title().strip(), synopsisOf(request), request.releaseYear(),
                request.ageRating(), MovieStatus.DRAFT, genresOf(request.genreIds()), clock.instant());
        return AdminMovieResponse.from(movies.save(movie), coverUrls);
    }

    AdminMovieResponse update(long id, MovieRequest request) {
        Movie movie = find(id);
        movie.updateDetails(request.title().strip(), synopsisOf(request), request.releaseYear(), request.ageRating(),
                genresOf(request.genreIds()), clock.instant());
        return AdminMovieResponse.from(movies.saveAndFlush(movie), coverUrls);
    }

    // os arquivos só são apagados depois do commit, pelo media, para uma remoção desfeita não perder o vídeo
    void delete(long id) {
        Movie movie = find(id);
        MovieDeleted deleted = new MovieDeleted(id, movie.getCoverPath(), movie.getOriginalPath(), movie.getHlsPath());
        if (movies.deleteUnlessProcessing(id) == 0) {
            if (movies.existsById(id)) {
                throw new MovieInProcessingException();
            }
            throw new MovieNotFoundException();
        }
        events.publishEvent(deleted);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean acceptsVideo(long movieId) {
        return acceptsVideo(movies.findStatusById(movieId).orElseThrow(MovieNotFoundException::new));
    }

    @Override
    public boolean startProcessing(long movieId, String originalPath) {
        if (movies.startProcessing(movieId, originalPath, clock.instant()) == 1) {
            return true;
        }
        if (!movies.existsById(movieId)) {
            throw new MovieNotFoundException();
        }
        return false;
    }

    @Override
    public void markReady(long movieId, String hlsPath, int durationSeconds) {
        if (movies.markReady(movieId, hlsPath, durationSeconds, clock.instant()) == 0) {
            log.warn("conversão do filme {} terminou, mas ele não estava mais em PROCESSING", movieId);
        }
    }

    @Override
    public void markFailed(long movieId, String message) {
        if (message.length() > FAILURE_MESSAGE_LENGTH) {
            throw new IllegalArgumentException("a mensagem de falha passa de " + FAILURE_MESSAGE_LENGTH + " caracteres");
        }
        if (movies.markFailed(movieId, message, clock.instant()) == 0) {
            log.warn("falha do filme {} não registrada, porque ele não estava mais em PROCESSING", movieId);
        }
    }

    @Override
    public int failInterruptedConversions(String message) {
        return movies.failAllProcessing(message, clock.instant());
    }

    @Override
    public Optional<String> replaceCover(long movieId, String coverPath) {
        Movie movie = movies.findForUpdate(movieId).orElseThrow(MovieNotFoundException::new);
        Optional<String> previous = Optional.ofNullable(movie.getCoverPath());
        movies.updateCover(movieId, coverPath, clock.instant());
        return previous.filter(path -> !path.equals(coverPath));
    }

    private Movie find(long id) {
        return movies.findById(id).orElseThrow(MovieNotFoundException::new);
    }

    private Set<Genre> genresOf(List<Long> ids) {
        Set<Long> distinct = new LinkedHashSet<>(ids);
        List<Genre> found = genres.findAllById(distinct);
        if (found.size() != distinct.size()) {
            throw new InvalidGenresException();
        }
        return new LinkedHashSet<>(found);
    }

    private static String synopsisOf(MovieRequest request) {
        return request.synopsis() == null ? "" : request.synopsis();
    }

    private static boolean acceptsVideo(MovieStatus status) {
        return status == MovieStatus.DRAFT || status == MovieStatus.FAILED;
    }
}
