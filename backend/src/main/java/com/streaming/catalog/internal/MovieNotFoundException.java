package com.streaming.catalog.internal;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

// título e detalhe vêm do messages.properties; serve também ao filme que existe mas não está disponível (rn04)
class MovieNotFoundException extends ErrorResponseException {

    MovieNotFoundException() {
        super(HttpStatus.NOT_FOUND);
    }
}
