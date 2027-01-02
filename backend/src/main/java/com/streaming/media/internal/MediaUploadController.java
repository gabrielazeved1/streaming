package com.streaming.media.internal;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.constraints.PositiveOrZero;
import java.io.InputStream;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// o corpo é o arquivo cru, lido aos poucos: não há campos para o bean validation conferir (exceção do plano)
@RestController
@RequestMapping("/api/v1/admin/movies/{id}")
@ApiResponse(responseCode = "400", description = "Parâmetro inválido ou arquivo ausente",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "401", description = "Sem sessão válida",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "403", description = "Só administradores",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "404", description = "Filme inexistente",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "413", description = "Arquivo grande demais",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "422", description = "Arquivo não reconhecido",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
class MediaUploadController {

    private final VideoUploadService videoUploads;
    private final CoverUploadService coverUploads;

    MediaUploadController(VideoUploadService videoUploads, CoverUploadService coverUploads) {
        this.videoUploads = videoUploads;
        this.coverUploads = coverUploads;
    }

    @Operation(summary = "Recebe ou troca a capa do filme, em qualquer estado",
            requestBody = @RequestBody(content = @Content(mediaType = "application/octet-stream",
                    schema = @Schema(type = "string", format = "binary"))))
    @ApiResponse(responseCode = "204", description = "Capa gravada")
    @PostMapping("/cover")
    ResponseEntity<Void> uploadCover(@PathVariable long id, InputStream body,
            @RequestHeader(value = "Content-Length", required = false)
            @PositiveOrZero(message = "O tamanho do corpo não pode ser negativo.") Long contentLength) {
        coverUploads.upload(id, body, contentLength);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Recebe o vídeo original e começa a conversão",
            requestBody = @RequestBody(content = @Content(mediaType = "application/octet-stream",
                    schema = @Schema(type = "string", format = "binary"))))
    @ApiResponse(responseCode = "202", description = "Recebido; a conversão começou")
    @ApiResponse(responseCode = "409", description = "O filme não aceita vídeo agora",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "Fila de conversão cheia",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/video")
    ResponseEntity<VideoUploadResponse> uploadVideo(@PathVariable long id, InputStream body,
            @RequestHeader(value = "Content-Length", required = false)
            @PositiveOrZero(message = "O tamanho do corpo não pode ser negativo.") Long contentLength) {
        return ResponseEntity.accepted().body(videoUploads.upload(id, body, contentLength));
    }
}
