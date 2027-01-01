package com.streaming.catalog;

// hlsPath e durationSeconds ficam nulos enquanto o filme não tem vídeo, e coverUrl enquanto não tem capa
public record ReadyMovie(long id, String title, String hlsPath, Integer durationSeconds, String coverUrl) {
}
