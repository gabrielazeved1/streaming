package com.streaming.catalog.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(name = "movies")
class Movie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 2000)
    private String synopsis;

    @Column(name = "release_year", nullable = false)
    private Integer releaseYear;

    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    @Column(name = "age_rating", nullable = false, length = 2)
    private String ageRating;

    @Column(name = "cover_path", length = 255)
    private String coverPath;

    // só o comando de conversão grava o caminho nesta fase
    @Column(name = "hls_path", length = 255, insertable = false, updatable = false)
    private String hlsPath;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MovieStatus status;

    // preenchido pelo default do banco
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    // em lote para que uma página de filmes custe uma consulta de gêneros, não uma por filme
    @ManyToMany
    @JoinTable(name = "movie_genres",
            joinColumns = @JoinColumn(name = "movie_id"),
            inverseJoinColumns = @JoinColumn(name = "genre_id"))
    @OrderBy("name")
    @BatchSize(size = 100)
    private Set<Genre> genres = new LinkedHashSet<>();

    protected Movie() {
    }

    Movie(String title, String synopsis, Integer releaseYear, String ageRating, MovieStatus status,
            Set<Genre> genres) {
        this.title = title;
        this.synopsis = synopsis;
        this.releaseYear = releaseYear;
        this.ageRating = ageRating;
        this.status = status;
        this.genres = new LinkedHashSet<>(genres);
    }

    Long getId() {
        return id;
    }

    String getTitle() {
        return title;
    }

    String getSynopsis() {
        return synopsis;
    }

    Integer getReleaseYear() {
        return releaseYear;
    }

    Integer getDurationSeconds() {
        return durationSeconds;
    }

    String getAgeRating() {
        return ageRating;
    }

    String getCoverPath() {
        return coverPath;
    }

    String getHlsPath() {
        return hlsPath;
    }

    MovieStatus getStatus() {
        return status;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    Set<Genre> getGenres() {
        return genres;
    }
}
