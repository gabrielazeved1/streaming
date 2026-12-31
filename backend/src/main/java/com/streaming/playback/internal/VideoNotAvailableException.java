package com.streaming.playback.internal;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

// título e detalhe vêm do messages.properties
class VideoNotAvailableException extends ErrorResponseException {

    VideoNotAvailableException() {
        super(HttpStatus.NOT_FOUND);
    }
}
