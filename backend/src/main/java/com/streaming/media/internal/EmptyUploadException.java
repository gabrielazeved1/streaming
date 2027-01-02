package com.streaming.media.internal;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

class EmptyUploadException extends ErrorResponseException {

    EmptyUploadException() {
        super(HttpStatus.BAD_REQUEST);
    }
}
