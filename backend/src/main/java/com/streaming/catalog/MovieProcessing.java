package com.streaming.catalog;

import java.util.Optional;

// usada pelo media para mudar o ciclo de vida do filme; o catalog não sabe quem a chama (adr-0001)
public interface MovieProcessing {

    // lança MovieNotFoundException se o filme não existe
    boolean acceptsVideo(long movieId);

    // false quando o estado não aceita vídeo, e MovieNotFoundException se o filme não existe
    boolean startProcessing(long movieId, String originalPath);

    void markReady(long movieId, String hlsPath, int durationSeconds);

    void markFailed(long movieId, String message);

    int failInterruptedConversions(String message);

    // devolve o caminho da capa anterior, para o media apagar o arquivo
    Optional<String> replaceCover(long movieId, String coverPath);
}
