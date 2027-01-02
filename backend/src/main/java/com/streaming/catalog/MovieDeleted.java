package com.streaming.catalog;

// publicado na remoção para o media apagar os arquivos depois do commit
public record MovieDeleted(long movieId, String coverPath, String originalPath, String hlsPath) {
}
