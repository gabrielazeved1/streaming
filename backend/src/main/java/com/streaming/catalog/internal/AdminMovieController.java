package com.streaming.catalog.internal;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/admin/movies")
@ApiResponse(responseCode = "400", description = "Dados ou parâmetro inválidos",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "401", description = "Sem sessão válida",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "403", description = "Só administradores",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
class AdminMovieController {

    private static final int MAX_PAGE_SIZE = 100;

    private final AdminMovieService adminMovieService;

    AdminMovieController(AdminMovieService adminMovieService) {
        this.adminMovieService = adminMovieService;
    }

    @Operation(summary = "Lista todos os filmes, em qualquer estado, com filtro por status")
    @ApiResponse(responseCode = "200", description = "Sucesso")
    @GetMapping
    PageResponse<AdminMovieResponse> list(
            @RequestParam(required = false) MovieStatus status,
            @RequestParam(defaultValue = "0") @PositiveOrZero(message = "A página não pode ser negativa.") int page,
            @RequestParam(defaultValue = "20") @Positive(message = "O tamanho da página deve ser maior que zero.") int size) {
        return adminMovieService.list(status, page, Math.min(size, MAX_PAGE_SIZE));
    }

    @Operation(summary = "Mostra um filme em qualquer estado")
    @ApiResponse(responseCode = "200", description = "Sucesso")
    @ApiResponse(responseCode = "404", description = "Filme inexistente",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/{id}")
    AdminMovieResponse get(@PathVariable long id) {
        return adminMovieService.get(id);
    }

    @Operation(summary = "Cadastra um filme em rascunho")
    @ApiResponse(responseCode = "201", description = "Criado")
    @PostMapping
    ResponseEntity<AdminMovieResponse> create(@Valid @RequestBody MovieRequest request) {
        AdminMovieResponse created = adminMovieService.create(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri()).body(created);
    }

    @Operation(summary = "Troca os dados de um filme, sem mudar o status")
    @ApiResponse(responseCode = "200", description = "Sucesso")
    @ApiResponse(responseCode = "404", description = "Filme inexistente",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PutMapping("/{id}")
    AdminMovieResponse update(@PathVariable long id, @Valid @RequestBody MovieRequest request) {
        return adminMovieService.update(id, request);
    }

    @Operation(summary = "Remove o filme, o progresso de todos e os arquivos")
    @ApiResponse(responseCode = "204", description = "Removido")
    @ApiResponse(responseCode = "404", description = "Filme inexistente",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Filme em conversão",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable long id) {
        adminMovieService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
