package com.streaming.catalog.internal;

record GenreResponse(Long id, String name) {

    static GenreResponse from(Genre genre) {
        return new GenreResponse(genre.getId(), genre.getName());
    }
}
