package com.streaming.catalog;

import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;

// o banco do testcontainers é compartilhado entre as classes e o teste dos exemplos deixa filmes nele
public final class CatalogTestData {

    private final JdbcTemplate jdbc;

    public CatalogTestData(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void clear() {
        jdbc.update("delete from movie_genres");
        jdbc.update("delete from movies");
    }

    public long genreId(String name) {
        return jdbc.queryForObject("select id from genres where name = ?", Long.class, name);
    }

    public long movie(String title, String status, Instant createdAt, String... genres) {
        return movie(title, status, createdAt, 2000, "L", null, null, genres);
    }

    // o caminho segue o layout por id que o comando de conversão grava
    public long movieWithVideo(String title, String status, Instant createdAt, Integer durationSeconds,
            String... genres) {
        long id = movie(title, status, createdAt, genres);
        jdbc.update("update movies set hls_path = 'movies/' || id || '/master.m3u8', duration_seconds = ? where id = ?",
                durationSeconds, id);
        return id;
    }

    public long movie(String title, String status, Instant createdAt, int releaseYear, String ageRating,
            Integer durationSeconds, String coverPath, String... genres) {
        long id = jdbc.queryForObject("""
                insert into movies (title, synopsis, release_year, age_rating, duration_seconds, cover_path, status,
                                    created_at, updated_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?) returning id""", Long.class,
                title, "Sinopse de " + title, releaseYear, ageRating, durationSeconds, coverPath, status,
                Timestamp.from(createdAt), Timestamp.from(createdAt));
        for (String genre : genres) {
            jdbc.update("insert into movie_genres (movie_id, genre_id) values (?, ?)", id, genreId(genre));
        }
        return id;
    }
}
