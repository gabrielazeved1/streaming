package com.streaming.playback.internal;

import com.streaming.catalog.MovieNotFoundException;
import com.streaming.catalog.ReadyMovie;
import com.streaming.catalog.ReadyMovies;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class PlaybackController {

    private final ReadyMovies readyMovies;
    private final VideoUrls videoUrls;
    private final ProgressService progressService;

    PlaybackController(ReadyMovies readyMovies, VideoUrls videoUrls, ProgressService progressService) {
        this.readyMovies = readyMovies;
        this.videoUrls = videoUrls;
        this.progressService = progressService;
    }

    // os erros são lançados fora do controller, então o springdoc só os conhece declarados
    @Operation(summary = "Devolve o endereço do vídeo de um filme disponível")
    @ApiResponse(responseCode = "200", description = "Sucesso")
    @ApiResponse(responseCode = "400", description = "Parâmetro inválido",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "Sem sessão válida",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Filme inexistente, indisponível ou ainda sem vídeo",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/movies/{id}/playback")
    PlaybackResponse getPlayback(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        ReadyMovie movie = readyMovies.findReady(id).orElseThrow(MovieNotFoundException::new);
        if (movie.hlsPath() == null) {
            throw new VideoNotAvailableException();
        }
        int resumePosition = progressService.resumePosition(Long.parseLong(jwt.getSubject()), movie);
        return new PlaybackResponse(movie.title(), videoUrls.urlFor(movie.hlsPath()), movie.durationSeconds(),
                resumePosition);
    }
}
