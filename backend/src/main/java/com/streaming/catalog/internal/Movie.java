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

    @Column(name = "age_rating", nullable = false, length = 2)
    private String ageRating;

    // as colunas do ciclo de vida só mudam por update condicional no repositório, para uma edição de dados
    // nunca regravar o status que a conversão acabou de mudar
    @Column(name = "duration_seconds", insertable = false, updatable = false)
    private Integer durationSeconds;

    @Column(name = "cover_path", length = 255, insertable = false, updatable = false)
    private String coverPath;

    @Column(name = "original_path", length = 255, insertable = false, updatable = false)
    private String originalPath;

    @Column(name = "hls_path", length = 255, insertable = false, updatable = false)
    private String hlsPath;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private MovieStatus status;

    @Column(name = "failure_message", length = 500, insertable = false, updatable = false)
    private String failureMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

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
            Set<Genre> genres, Instant now) {
        this.title = title;
        this.synopsis = synopsis;
        this.releaseYear = releaseYear;
        this.ageRating = ageRating;
        this.status = status;
        this.genres = new LinkedHashSet<>(genres);
        this.createdAt = now;
        this.updatedAt = now;
    }

    void updateDetails(String title, String synopsis, int releaseYear, String ageRating, Set<Genre> genres,
            Instant now) {
        this.title = title;
        this.synopsis = synopsis;
        this.releaseYear = releaseYear;
        this.ageRating = ageRating;
        this.genres = new LinkedHashSet<>(genres);
        this.updatedAt = now;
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

    String getOriginalPath() {
        return originalPath;
    }

    String getFailureMessage() {
        return failureMessage;
    }

    MovieStatus getStatus() {
        return status;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    Instant getUpdatedAt() {
        return updatedAt;
    }

    Set<Genre> getGenres() {
        return genres;
    }
}
