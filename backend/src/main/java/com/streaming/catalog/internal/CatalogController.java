package com.streaming.catalog.internal;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// o springdoc não descobre sozinho os erros lançados fora do controller, e 400 e 401 valem para as três rotas
// com respostas declaradas, a 200 também precisa ser (o esquema vem do tipo de retorno)
@RestController
@RequestMapping("/api/v1")
@ApiResponse(responseCode = "200", description = "Sucesso")
@ApiResponse(responseCode = "400", description = "Parâmetro inválido",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "401", description = "Sem sessão válida",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
class CatalogController {

    private static final int MAX_PAGE_SIZE = 100;

    private final CatalogService catalogService;

    CatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @Operation(summary = "Lista os filmes disponíveis, com busca por título e filtro por gênero")
    @GetMapping("/movies")
    PageResponse<MovieSummaryResponse> listMovies(
            @RequestParam(required = false) @Size(max = 100, message = "A busca pode ter no máximo 100 caracteres.") String search,
            @RequestParam(required = false) Long genreId,
            @RequestParam(defaultValue = "0") @PositiveOrZero(message = "A página não pode ser negativa.") int page,
            @RequestParam(defaultValue = "20") @Positive(message = "O tamanho da página deve ser maior que zero.") int size) {
        return catalogService.listMovies(search, genreId, page, Math.min(size, MAX_PAGE_SIZE));
    }

    @Operation(summary = "Mostra os detalhes de um filme disponível")
    @ApiResponse(responseCode = "404", description = "Filme inexistente ou indisponível",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/movies/{id}")
    MovieDetailResponse getMovie(@PathVariable long id) {
        return catalogService.getMovie(id);
    }

    @Operation(summary = "Lista os gêneros em ordem alfabética")
    @GetMapping("/genres")
    PageResponse<GenreResponse> listGenres(
            @RequestParam(defaultValue = "0") @PositiveOrZero(message = "A página não pode ser negativa.") int page,
            @RequestParam(defaultValue = "20") @Positive(message = "O tamanho da página deve ser maior que zero.") int size) {
        return catalogService.listGenres(page, Math.min(size, MAX_PAGE_SIZE));
    }
}
