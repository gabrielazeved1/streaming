package com.streaming.playback.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;

// só leitura: a gravação é o upsert do repositório, que não corre o risco de dois inserts concorrentes
@Entity
@Table(name = "watch_progress")
@IdClass(WatchProgressId.class)
class WatchProgress {

    private static final int COMPLETED_PERCENT = 95;

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Id
    @Column(name = "movie_id")
    private Long movieId;

    @Column(name = "position_seconds", nullable = false)
    private int positionSeconds;

    @Column(nullable = false)
    private boolean completed;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected WatchProgress() {
    }

    WatchProgress(Long userId, Long movieId, int positionSeconds, boolean completed, Instant updatedAt) {
        this.userId = userId;
        this.movieId = movieId;
        this.positionSeconds = positionSeconds;
        this.completed = completed;
        this.updatedAt = updatedAt;
    }

    static boolean isValidPosition(int position, int duration) {
        return position >= 0 && position <= duration;
    }

    // em inteiros, para os 95% não dependerem de arredondamento de ponto flutuante (rn14)
    static boolean isCompleted(int position, int duration) {
        return (long) position * 100 >= (long) duration * COMPLETED_PERCENT;
    }

    // a posição acima da duração cobre um vídeo trocado por outro mais curto
    int resumePosition(int duration) {
        return !completed && positionSeconds >= 1 && positionSeconds <= duration ? positionSeconds : 0;
    }

    Long getMovieId() {
        return movieId;
    }

    int getPositionSeconds() {
        return positionSeconds;
    }
}
