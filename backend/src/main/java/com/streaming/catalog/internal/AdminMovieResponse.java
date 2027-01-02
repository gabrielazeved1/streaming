package com.streaming.catalog.internal;

import java.time.Instant;
import java.util.List;

// o admin vê o ciclo de vida, mas nenhum caminho do disco de mídia
record AdminMovieResponse(Long id, String title, String synopsis, Integer releaseYear, String ageRating,
        List<GenreResponse> genres, String coverUrl, String status, Integer durationSeconds, String failureMessage,
        boolean hasVideo, Instant createdAt, Instant updatedAt) {

    static AdminMovieResponse from(Movie movie, CoverUrls coverUrls) {
        return new AdminMovieResponse(movie.getId(), movie.getTitle(), movie.getSynopsis(), movie.getReleaseYear(),
                movie.getAgeRating(), movie.getGenres().stream().map(GenreResponse::from).toList(),
                coverUrls.urlFor(movie.getCoverPath()), movie.getStatus().name(), movie.getDurationSeconds(),
                movie.getFailureMessage(), movie.getHlsPath() != null, movie.getCreatedAt(), movie.getUpdatedAt());
    }
}
