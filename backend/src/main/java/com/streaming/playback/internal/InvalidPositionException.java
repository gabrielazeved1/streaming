package com.streaming.playback.internal;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

// título e detalhe vêm do messages.properties
class InvalidPositionException extends ErrorResponseException {

    InvalidPositionException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT);
    }
}
