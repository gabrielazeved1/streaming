package com.streaming.media.internal;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

class UnsupportedCoverException extends ErrorResponseException {

    UnsupportedCoverException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT);
    }
}
