package com.streaming.catalog;

// hlsPath e durationSeconds ficam nulos enquanto o filme não tem vídeo
public record ReadyMovie(long id, String title, String hlsPath, Integer durationSeconds) {
}
