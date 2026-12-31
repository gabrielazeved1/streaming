package com.streaming.catalog.internal;

import java.util.List;

// hasVideo e não o caminho: o disco de mídia não aparece na api
record MovieDetailResponse(Long id, String title, String synopsis, Integer releaseYear, String ageRating,
        Integer durationSeconds, List<GenreResponse> genres, String coverUrl, boolean hasVideo) {

    static MovieDetailResponse from(Movie movie, CoverUrls coverUrls) {
        return new MovieDetailResponse(movie.getId(), movie.getTitle(), movie.getSynopsis(), movie.getReleaseYear(),
                movie.getAgeRating(), movie.getDurationSeconds(),
                movie.getGenres().stream().map(GenreResponse::from).toList(), coverUrls.urlFor(movie.getCoverPath()),
                movie.getHlsPath() != null);
    }
}
