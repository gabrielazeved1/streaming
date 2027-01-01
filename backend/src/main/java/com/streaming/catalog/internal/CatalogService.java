package com.streaming.catalog.internal;

import static org.springframework.data.domain.Sort.Order.desc;

import com.streaming.catalog.MovieNotFoundException;
import com.streaming.catalog.ReadyMovie;
import com.streaming.catalog.ReadyMovies;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class CatalogService implements ReadyMovies {

    // o id desempata filmes criados no mesmo instante, para nenhum repetir ou sumir entre páginas
    private static final Sort NEWEST_FIRST = Sort.by(desc("createdAt"), desc("id"));
    private static final char LIKE_ESCAPE = '\\';

    private final MovieRepository movies;
    private final GenreRepository genres;
    private final CoverUrls coverUrls;

    CatalogService(MovieRepository movies, GenreRepository genres, CoverUrls coverUrls) {
        this.movies = movies;
        this.genres = genres;
        this.coverUrls = coverUrls;
    }

    PageResponse<MovieSummaryResponse> listMovies(String search, Long genreId, int page, int size) {
        Specification<Movie> filter = isReady();
        String term = search == null ? "" : search.trim();
        if (!term.isEmpty()) {
            filter = filter.and(titleContains(term));
        }
        if (genreId != null) {
            filter = filter.and(hasGenre(genreId));
        }
        var result = movies.findAll(filter, PageRequest.of(page, size, NEWEST_FIRST));
        return PageResponse.from(result, movie -> MovieSummaryResponse.from(movie, coverUrls));
    }

    MovieDetailResponse getMovie(long id) {
        return movies.findOne(isReady().and(hasId(id)))
                .map(movie -> MovieDetailResponse.from(movie, coverUrls))
                .orElseThrow(MovieNotFoundException::new);
    }

    @Override
    public Optional<ReadyMovie> findReady(long id) {
        return movies.findOne(isReady().and(hasId(id))).map(this::toReadyMovie);
    }

    @Override
    public List<ReadyMovie> findReady(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return movies.findAll(isReady().and(hasIdIn(ids))).stream().map(this::toReadyMovie).toList();
    }

    private ReadyMovie toReadyMovie(Movie movie) {
        return new ReadyMovie(movie.getId(), movie.getTitle(), movie.getHlsPath(), movie.getDurationSeconds(),
                coverUrls.urlFor(movie.getCoverPath()));
    }

    PageResponse<GenreResponse> listGenres(int page, int size) {
        return PageResponse.from(genres.findAll(PageRequest.of(page, size, Sort.by("name"))), GenreResponse::from);
    }

    private static Specification<Movie> isReady() {
        return (root, query, cb) -> cb.equal(root.get("status"), MovieStatus.READY);
    }

    private static Specification<Movie> hasId(long id) {
        return (root, query, cb) -> cb.equal(root.get("id"), id);
    }

    private static Specification<Movie> hasIdIn(Collection<Long> ids) {
        return (root, query, cb) -> root.get("id").in(ids);
    }

    // o unaccent vem antes do lower para que a comparação fique toda em ascii
    private static Specification<Movie> titleContains(String term) {
        String pattern = "%" + escapeLike(term) + "%";
        return (root, query, cb) -> cb.like(
                cb.lower(cb.function("unaccent", String.class, root.get("title"))),
                cb.lower(cb.function("unaccent", String.class, cb.literal(pattern))),
                LIKE_ESCAPE);
    }

    // exists em vez de join: um filme com vários gêneros aparece uma vez só e o total da página fica certo
    private static Specification<Movie> hasGenre(long genreId) {
        return (root, query, cb) -> {
            Subquery<Long> withGenre = query.subquery(Long.class);
            Root<Movie> movie = withGenre.correlate(root);
            Join<Movie, Genre> genre = movie.join("genres");
            withGenre.select(genre.get("id")).where(cb.equal(genre.get("id"), genreId));
            return cb.exists(withGenre);
        };
    }

    private static String escapeLike(String term) {
        return term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
