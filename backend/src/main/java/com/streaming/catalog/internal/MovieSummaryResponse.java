package com.streaming.catalog.internal;

import java.util.List;

record MovieSummaryResponse(Long id, String title, Integer releaseYear, String ageRating, List<GenreResponse> genres,
        String coverUrl) {

    static MovieSummaryResponse from(Movie movie, CoverUrls coverUrls) {
        return new MovieSummaryResponse(movie.getId(), movie.getTitle(), movie.getReleaseYear(), movie.getAgeRating(),
                movie.getGenres().stream().map(GenreResponse::from).toList(), coverUrls.urlFor(movie.getCoverPath()));
    }
}
