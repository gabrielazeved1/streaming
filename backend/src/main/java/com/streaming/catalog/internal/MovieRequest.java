package com.streaming.catalog.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

record MovieRequest(
        @NotBlank(message = "Informe o título.")
        @Size(max = 200, message = "O título pode ter no máximo 200 caracteres.")
        String title,

        @Size(max = 2000, message = "A sinopse pode ter no máximo 2000 caracteres.")
        String synopsis,

        @NotNull(message = "Informe o ano.")
        @ReleaseYear
        Integer releaseYear,

        @NotNull(message = "Escolha uma classificação indicativa válida.")
        @Pattern(regexp = "L|10|12|14|16|18", message = "Escolha uma classificação indicativa válida.")
        String ageRating,

        @NotEmpty(message = "Escolha ao menos um gênero.")
        List<@NotNull(message = "Gênero inexistente.") Long> genreIds) {
}
