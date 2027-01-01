package com.streaming.playback.internal;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class ProgressController {

    private final ProgressService progressService;

    ProgressController(ProgressService progressService) {
        this.progressService = progressService;
    }

    // os erros são lançados fora do controller, então o springdoc só os conhece declarados
    @Operation(summary = "Grava a posição da pessoa logada num filme")
    @ApiResponse(responseCode = "204", description = "Posição gravada")
    @ApiResponse(responseCode = "400", description = "Parâmetro ou corpo inválido",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "Sem sessão válida",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Filme inexistente, indisponível ou ainda sem vídeo",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "Posição fora da duração do filme",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PutMapping("/progress/{movieId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void save(@PathVariable long movieId, @Valid @RequestBody SaveProgressRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        progressService.save(Long.parseLong(jwt.getSubject()), movieId, request.positionSeconds());
    }

    @Operation(summary = "Lista até 20 filmes começados e não concluídos, do assistido mais recentemente para o mais antigo")
    @ApiResponse(responseCode = "200", description = "Sucesso")
    @ApiResponse(responseCode = "401", description = "Sem sessão válida",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/progress/continue-watching")
    List<ContinueWatchingItem> continueWatching(@AuthenticationPrincipal Jwt jwt) {
        return progressService.continueWatching(Long.parseLong(jwt.getSubject()));
    }
}
