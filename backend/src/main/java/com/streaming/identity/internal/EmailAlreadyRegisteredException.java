package com.streaming.identity.internal;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

// título e detalhe vêm do messages.properties
class EmailAlreadyRegisteredException extends ErrorResponseException {

    EmailAlreadyRegisteredException() {
        super(HttpStatus.CONFLICT);
    }
}
