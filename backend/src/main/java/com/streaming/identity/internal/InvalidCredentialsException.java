package com.streaming.identity.internal;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

// não estende AuthenticationException para não cair na resposta genérica de "não autenticado"
class InvalidCredentialsException extends ErrorResponseException {

    InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED);
    }
}
