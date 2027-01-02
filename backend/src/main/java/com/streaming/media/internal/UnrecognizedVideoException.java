package com.streaming.media.internal;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

class UnrecognizedVideoException extends ErrorResponseException {

    UnrecognizedVideoException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT);
    }
}
