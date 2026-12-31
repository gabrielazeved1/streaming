package com.streaming.playback.internal;

import com.streaming.catalog.ReadyMovies;
import io.swagger.v3.oas.annotations.Hidden;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

// consultada pelo auth_request do nginx a cada arquivo de vídeo (adr-0003)
// o nginx transforma em 500 qualquer resposta fora de 2xx, 401 e 403, então o que não libera é 403 sem corpo
@Hidden
@RestController
class VideoAccessController {

    // sem ponto-ponto nem barra dupla: o id do endereço é o mesmo da pasta que o nginx vai servir
    private static final Pattern VIDEO_FILE =
            Pattern.compile("^/videos/movies/(\\d{1,18})/[A-Za-z0-9_\\-]+(/[A-Za-z0-9_\\-]+)?\\.(m3u8|ts)$");

    private final ReadyMovies readyMovies;

    VideoAccessController(ReadyMovies readyMovies) {
        this.readyMovies = readyMovies;
    }

    @GetMapping("/internal/video-access")
    ResponseEntity<Void> authorize(@RequestHeader(name = "X-Original-URI", required = false) String originalUri) {
        if (originalUri == null) {
            return forbidden();
        }
        Matcher file = VIDEO_FILE.matcher(originalUri);
        if (!file.matches()) {
            return forbidden();
        }
        long movieId = Long.parseLong(file.group(1));
        return readyMovies.findReady(movieId).isPresent() ? ResponseEntity.noContent().build() : forbidden();
    }

    private static ResponseEntity<Void> forbidden() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }
}
