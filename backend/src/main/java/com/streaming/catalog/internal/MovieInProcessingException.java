package com.streaming.catalog.internal;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

class MovieInProcessingException extends ErrorResponseException {

    MovieInProcessingException() {
        super(HttpStatus.CONFLICT);
    }
}
