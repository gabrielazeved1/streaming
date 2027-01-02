package com.streaming.catalog.internal;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

// mesmo formato dos erros de campo do bean validation, para a tela marcar o campo
class InvalidGenresException extends ErrorResponseException {

    private record FieldError(String field, String message) {
    }

    InvalidGenresException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setProperty("errors", List.of(new FieldError("genreIds", "Gênero inexistente.")));
    }
}
